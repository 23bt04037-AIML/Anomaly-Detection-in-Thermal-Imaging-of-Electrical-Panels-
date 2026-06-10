package com.example.thermal;

import org.opencv.core.Rect;
import org.opencv.core.Scalar;

public class Detection {
    private String className;
    private Rect bbox;
    private Scalar color;

    public Detection(String className, Rect bbox, Scalar color) {
        this.className = className;
        this.bbox = bbox;
        this.color = color;
    }

    public String getClassName() {
        return className;
    }

    public Rect getBbox() {
        return bbox;
    }

    public Scalar getColor() {
        return color;
    }

    @Override
    public String toString() {
        return className + " " + bbox;
    }
}
