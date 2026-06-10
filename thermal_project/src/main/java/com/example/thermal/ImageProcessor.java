package com.example.thermal;

import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.Point;
import org.opencv.core.Rect;
import org.opencv.core.Scalar;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

public class ImageProcessor {

    /**
     * Legacy processing (deprecated - use extractFeatures instead)
     */
    /**
     * Extract thermal features matching notebook pipeline
     */
    public static ThermalFeatures extractFeatures(Mat src) {
        if (src.empty()) {
            return new ThermalFeatures();
        }

        int height = src.height();
        int width = src.width();
        Rect roiRect = new Rect((int) (width * 0.3), (int) (height * 0.3),
                (int) (width * 0.4), (int) (height * 0.4));

        Mat gray = new Mat();
        Imgproc.cvtColor(src, gray, Imgproc.COLOR_BGR2GRAY);

        // Normalize to 0-255
        Mat normalized = new Mat();
        Core.normalize(gray, normalized, 0, 255, Core.NORM_MINMAX);

        // Blurs
        Mat gaussianBlurred = new Mat();
        Imgproc.GaussianBlur(normalized, gaussianBlurred, new Size(5, 5), 0);
        Mat medianBlurred = new Mat();
        Imgproc.medianBlur(gaussianBlurred, medianBlurred, 5);

        Mat roi = new Mat(medianBlurred, roiRect);

        // Features
        double maxTemp = Core.minMaxLoc(roi).maxVal;
        Scalar meanScalar = Core.mean(roi);
        double avgTemp = meanScalar.val[0];

        // Std dev
        Mat diff = new Mat();
        Core.subtract(roi, new Scalar(avgTemp), diff);
        Mat sqDiff = new Mat();
        Core.multiply(diff, diff, sqDiff);
        Scalar varScalar = Core.mean(sqDiff);
        double stdTemp = Math.sqrt(varScalar.val[0]);

        // Thermal gradient (Sobel magnitude mean)
        Mat sobelX = new Mat();
        Mat sobelY = new Mat();
        Imgproc.Sobel(roi, sobelX, CvType.CV_32F, 1, 0, 3, 1, 0, Core.BORDER_DEFAULT);
        Imgproc.Sobel(roi, sobelY, CvType.CV_32F, 0, 1, 3, 1, 0, Core.BORDER_DEFAULT);
        Mat gradMag = new Mat();
        Core.magnitude(sobelX, sobelY, gradMag);
        double thermalGrad = Core.mean(gradMag).val[0];

        // Hotspot intensity (mean of hot pixels > avg + 2*std)
        double hotThresh = avgTemp + 2 * stdTemp;
        Mat hotMask = new Mat();
        Core.compare(roi, new Scalar(hotThresh), hotMask, Core.CMP_GT);
        Scalar hotMeanScalar = Core.mean(roi, hotMask);
        long hotCount = Core.countNonZero(hotMask);
        double hotspotInt = hotCount > 0 ? hotMeanScalar.val[0] : 0.0;

        // Cleanup
        gray.release();
        normalized.release();
        gaussianBlurred.release();
        medianBlurred.release();
        roi.release();
        diff.release();
        sqDiff.release();
        sobelX.release();
        sobelY.release();
        gradMag.release();
        hotMask.release();

        return new ThermalFeatures(maxTemp, avgTemp, stdTemp, thermalGrad, hotspotInt);
    }

    /**
     * Get processed ROI image for visualization (blurred ROI with bounding rect and
     * hotspot overlay)
     */
    public static Mat getProcessedROIImage(Mat src) {
        if (src.empty()) {
            return new Mat();
        }

        int height = src.height();
        int width = src.width();
        Rect roiRect = new Rect((int) (width * 0.3), (int) (height * 0.3),
                (int) (width * 0.4), (int) (height * 0.4));

        Mat gray = new Mat();
        Imgproc.cvtColor(src, gray, Imgproc.COLOR_BGR2GRAY);
        Mat normalized = new Mat();
        Core.normalize(gray, normalized, 0, 255, Core.NORM_MINMAX);
        Mat gaussianBlurred = new Mat();
        Imgproc.GaussianBlur(normalized, gaussianBlurred, new Size(5, 5), 0);
        Mat roiProcessed = new Mat(gaussianBlurred, roiRect);

        // Draw ROI rect (will be full image size later)
        Mat vis = roiProcessed.clone();
        Scalar green = new Scalar(0, 255, 0);
        Imgproc.rectangle(vis, new Point(0, 0), new Point(roiRect.width, roiRect.height), green, 3);

        // Simple hotspot overlay (brighten hot pixels)
        Mat binaryHot = new Mat();
        Scalar threshHot = new Scalar(150); // empirical hot threshold
        Core.compare(vis, threshHot, binaryHot, Core.CMP_GT);
        vis.setTo(new Scalar(255, 255, 255), binaryHot); // white hotspot highlight

        // Cleanup intermediates
        gray.release();
        normalized.release();
        gaussianBlurred.release();
        binaryHot.release();

        return vis;
    }

    /**
     * Legacy: Process thermal image for anomaly detection (deprecated, use
     * extractFeatures)
     */
    /**
     * Draw annotation bounding boxes on image
     */
    public static Mat drawAnnotations(Mat image, String filename) {
        java.util.List<Annotation> anns = AnnotationDetectionService.getAnnotationsForImage(filename);
        return AnnotationDetectionService.drawAnnotations(image, anns);
    }

    public static Mat process(Mat src) {
        if (src.empty()) {
            return new Mat();
        }

        Mat gray = new Mat();
        Mat blurred = new Mat();
        Mat thresh = new Mat();

        // 1. Convert to grayscale
        Imgproc.cvtColor(src, gray, Imgproc.COLOR_BGR2GRAY);

        // 2. Gaussian blur to reduce noise
        Imgproc.GaussianBlur(gray, blurred, new Size(5, 5), 0);

        // 3. Adaptive threshold for hot spot detection (thermal images: hot=white)
        Imgproc.adaptiveThreshold(blurred, thresh, 255, Imgproc.ADAPTIVE_THRESH_MEAN_C,
                Imgproc.THRESH_BINARY, 15, 8);

        return thresh;
    }
}
