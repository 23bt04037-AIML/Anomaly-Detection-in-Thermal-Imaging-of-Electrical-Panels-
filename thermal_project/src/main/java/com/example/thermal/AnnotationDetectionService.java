package com.example.thermal;

import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import org.opencv.core.Mat;
import org.opencv.imgproc.Imgproc;

/**
 * Loads _annotations.csv and maps each image filename → list of Annotations.
 *
 * Expected CSV format (Roboflow export):
 *   filename, width, height, class, xmin, ymin, xmax, ymax
 *
 * Coordinates in the CSV are PIXEL values. We normalise them to [0,1] on load
 * so Annotation.toRect(w,h) can scale back to any display size.
 *
 * BUG FIXED (original): parts.length >= 7 check + reading parts[7] → AIOBE.
 *                        Fixed to >= 8 and correct column indices.
 */
public class AnnotationDetectionService {

    // filename (lowercase) → list of Annotation
    private static final Map<String, List<Annotation>> annotationsMap = new HashMap<>();

    static {
        loadAnnotations();
    }

    // ──────────────────────────────────────────────────────────────────────────
    private static void loadAnnotations() {
        String csvPath = "_annotations.csv";

        // Try a few common locations
        String[] candidates = {
            csvPath,
            "data/_annotations.csv",
            "src/main/resources/_annotations.csv"
        };

        for (String path : candidates) {
            if (Files.exists(Paths.get(path))) {
                csvPath = path;
                break;
            }
        }

        try (BufferedReader br = Files.newBufferedReader(Paths.get(csvPath))) {
            String header = br.readLine();           // skip header row
            if (header == null) return;

            String line;
            int loaded = 0, skipped = 0;

            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;

                // Handle quoted fields (e.g. "hotspot and loose connection")
                String[] parts = splitCsvLine(line);

                // Need at least 8 columns: filename,width,height,class,xmin,ymin,xmax,ymax
                // BUG FIX: original code had >= 7 but read index 7 → ArrayIndexOutOfBoundsException
                if (parts.length < 8) { skipped++; continue; }

                try {
                    String filename  = parts[0].trim().toLowerCase();
                    int    imgWidth  = Integer.parseInt(parts[1].trim());
                    int    imgHeight = Integer.parseInt(parts[2].trim());
                    String className = parts[3].trim().replace("\"", "");

                    // Pixel coords from CSV — normalise to [0,1]
                    // BUG FIX: original code treated pixel values as already normalised
                    double xmin = Double.parseDouble(parts[4].trim()) / imgWidth;
                    double ymin = Double.parseDouble(parts[5].trim()) / imgHeight;
                    double xmax = Double.parseDouble(parts[6].trim()) / imgWidth;
                    double ymax = Double.parseDouble(parts[7].trim()) / imgHeight;

                    // Clamp to [0,1]
                    xmin = Math.max(0, Math.min(1, xmin));
                    ymin = Math.max(0, Math.min(1, ymin));
                    xmax = Math.max(0, Math.min(1, xmax));
                    ymax = Math.max(0, Math.min(1, ymax));

                    annotationsMap
                        .computeIfAbsent(filename, k -> new ArrayList<>())
                        .add(new Annotation(className, xmin, ymin, xmax, ymax));
                    loaded++;

                } catch (NumberFormatException nfe) {
                    skipped++;
                }
            }
            System.out.printf("[Annotations] Loaded %d annotations (%d skipped) from %s%n",
                    loaded, skipped, csvPath);

        } catch (Exception e) {
            System.err.println("[Annotations] Warning: could not load CSV: " + e.getMessage());
            System.err.println("  → Make sure _annotations.csv is in the project root.");
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    /** Returns annotations for a given image filename (case-insensitive). */
    public static List<Annotation> getAnnotationsForImage(String filename) {
        if (filename == null) return Collections.emptyList();
        String key = filename.trim().toLowerCase();
        // Try exact match first, then strip directory prefixes
        if (annotationsMap.containsKey(key)) return annotationsMap.get(key);
        // Strip path separators
        String baseName = key.contains("/")  ? key.substring(key.lastIndexOf('/') + 1)  : key;
        baseName        = baseName.contains("\\") ? baseName.substring(baseName.lastIndexOf('\\') + 1) : baseName;
        return annotationsMap.getOrDefault(baseName, Collections.emptyList());
    }

    // ──────────────────────────────────────────────────────────────────────────
    /**
     * Run annotation-based detection on an image Mat.
     * Returns a fully populated Result object.
     */
    public static Result detect(Mat image, String filename, String panelId) {
        List<Annotation> anns = getAnnotationsForImage(filename);
        List<Detection>  detections = new ArrayList<>();

        for (Annotation ann : anns) {
            detections.add(new Detection(
                    ann.getClassName(),
                    ann.toRect(image.width(), image.height()),
                    ann.getColor()));
        }

        // Primary fault = most frequent class label
        String primaryType = anns.isEmpty() ? "None"
                : anns.stream()
                      .collect(Collectors.groupingBy(Annotation::getClassName, Collectors.counting()))
                      .entrySet().stream()
                      .max(Map.Entry.comparingByValue())
                      .map(Map.Entry::getKey)
                      .orElse("None");

        boolean hasHotspot = anns.stream().anyMatch(Annotation::isHotspot);
        String  status     = hasHotspot ? "FAULT" : "NORMAL";
        String  severity   = anns.isEmpty() ? "NORMAL" : (hasHotspot ? "CRITICAL" : "WARNING");

        // Anomaly score: fraction of image area covered by bounding boxes (capped at 1)
        double coveredArea = anns.stream()
                .mapToDouble(a -> (a.getXmax() - a.getXmin()) * (a.getYmax() - a.getYmin()))
                .sum();
        double anomalyScore = Math.min(1.0, coveredArea);

        Result result = new Result(status, 0.0, LocalDateTime.now(), panelId, anomalyScore);
        result.setSeverity(severity);
        result.setFilename(filename);
        result.setDetections(detections);
        result.setFaultCount(anns.size());
        result.setPrimaryFaultType(primaryType);

        return result;
    }

    // ──────────────────────────────────────────────────────────────────────────
    /** Draw all bounding boxes for a filename onto a Mat clone. */
    public static Mat drawAnnotations(Mat image, List<Annotation> anns) {
        Mat vis = image.clone();
        for (Annotation ann : anns) {
            org.opencv.core.Rect  rect  = ann.toRect(image.width(), image.height());
            org.opencv.core.Scalar color = ann.getColor();

            Imgproc.rectangle(vis, rect.tl(), rect.br(), color, 3);

            // Label with background for readability
            String label     = ann.getClassName();
            int    baseline[] = {0};
            org.opencv.core.Size textSize = Imgproc.getTextSize(
                    label, Imgproc.FONT_HERSHEY_SIMPLEX, 0.6, 2, baseline);

            org.opencv.core.Point textOrg = new org.opencv.core.Point(
                    rect.x, Math.max(rect.y - 6, textSize.height + 4));

            // Black background rect for text
            Imgproc.rectangle(vis,
                    new org.opencv.core.Point(textOrg.x, textOrg.y - textSize.height - 4),
                    new org.opencv.core.Point(textOrg.x + textSize.width, textOrg.y + 4),
                    new org.opencv.core.Scalar(0, 0, 0), -1);

            Imgproc.putText(vis, label, textOrg,
                    Imgproc.FONT_HERSHEY_SIMPLEX, 0.6, color, 2);
        }
        return vis;
    }

    // ──────────────────────────────────────────────────────────────────────────
    /** How many unique filenames are loaded. */
    public static int getLoadedImageCount() { return annotationsMap.size(); }

    /** Returns all loaded filenames (for debugging). */
    public static Set<String> getLoadedFilenames() { return Collections.unmodifiableSet(annotationsMap.keySet()); }

    // ──────────────────────────────────────────────────────────────────────────
    /**
     * Minimal CSV splitter that respects double-quoted fields.
     * e.g.  abc,123,"hotspot and loose connection",0,0,100,100
     */
    private static String[] splitCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        boolean inQuotes = false;
        StringBuilder cur = new StringBuilder();
        for (char c : line.toCharArray()) {
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ',' && !inQuotes) {
                fields.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        fields.add(cur.toString());
        return fields.toArray(new String[0]);
    }
}
