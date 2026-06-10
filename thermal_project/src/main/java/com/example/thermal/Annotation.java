package com.example.thermal;

import org.opencv.core.Rect;
import org.opencv.core.Scalar;

/**
 * Represents a single bounding-box annotation from _annotations.csv.
 * Coordinates are stored as normalized floats [0.0, 1.0].
 */
public class Annotation {
    private String className;
    private double xmin, ymin, xmax, ymax; // normalized [0,1]

    public Annotation(String className, double xmin, double ymin, double xmax, double ymax) {
        this.className = className;
        this.xmin = xmin;
        this.ymin = ymin;
        this.xmax = xmax;
        this.ymax = ymax;
    }

    public String getClassName()              { return className; }
    public void setClassName(String c)        { this.className = c; }
    public double getXmin()                   { return xmin; }
    public double getYmin()                   { return ymin; }
    public double getXmax()                   { return xmax; }
    public double getYmax()                   { return ymax; }

    /** Convert normalized coords to pixel Rect. */
    public Rect toRect(int width, int height) {
        int x = (int) Math.max(0, xmin * width);
        int y = (int) Math.max(0, ymin * height);
        int w = (int) Math.min(width  - x, (xmax - xmin) * width);
        int h = (int) Math.min(height - y, (ymax - ymin) * height);
        return new Rect(x, y, Math.max(1, w), Math.max(1, h));
    }

    /** BGR colour for bounding-box drawing. */
    public Scalar getColor() {
        return switch (className.toLowerCase()) {
            case "hotspot"                    -> new Scalar(0, 0, 255);     // Red
            case "hotspot and loose connection" -> new Scalar(0, 165, 255); // Orange
            case "breaker"                    -> new Scalar(255, 0, 0);     // Blue
            default                           -> new Scalar(128, 128, 128); // Gray
        };
    }

    public boolean isHotspot() {
        return className.toLowerCase().contains("hotspot");
    }

    @Override
    public String toString() {
        return String.format("%s [%.2f,%.2f → %.2f,%.2f]", className, xmin, ymin, xmax, ymax);
    }
}
