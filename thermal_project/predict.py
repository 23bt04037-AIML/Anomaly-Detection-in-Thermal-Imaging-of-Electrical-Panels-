#!/usr/bin/env python3
"""
predict.py  –  Thermal Image Anomaly Detector
================================================
Called by Java (PythonBridgeService) via ProcessBuilder:

    python predict.py --image <path> --annotations _annotations.csv --panel Panel-A1

Outputs a single JSON object to stdout, e.g.:

    {
      "status":       "FAULT",
      "severity":     "CRITICAL",
      "panel_id":     "Panel-A1",
      "filename":     "image.jpg",
      "fault_count":  2,
      "primary_fault":"hotspot",
      "classes":      "hotspot, breaker",
      "max_temp":     87.4,
      "avg_temp":     52.1,
      "anomaly_score":0.73,
      "annotated_image": "/tmp/annotated_image.jpg"
    }

If --model is provided and the model file exists, the CNN/RF model is used.
Otherwise falls back to annotation-based (CSV) or pure image analysis.

Dependencies:
    pip install opencv-python numpy scikit-learn joblib
"""

import argparse
import csv
import json
import os
import sys
import traceback
from pathlib import Path

import cv2
import numpy as np

# ──────────────────────────────────────────────────────────────────────────────
# Argument parsing
# ──────────────────────────────────────────────────────────────────────────────
def parse_args():
    p = argparse.ArgumentParser(description="Thermal image anomaly detection")
    p.add_argument("--image",       required=True,  help="Path to thermal image")
    p.add_argument("--panel",       default="UNKNOWN", help="Panel ID")
    p.add_argument("--annotations", default="_annotations.csv",
                   help="Path to _annotations.csv (Roboflow format)")
    p.add_argument("--model",       default="thermal_model.pkl",
                   help="Path to trained sklearn/joblib model (.pkl)")
    p.add_argument("--output-dir",  default=None,
                   help="Where to save annotated image (default: same folder as image)")
    return p.parse_args()


# ──────────────────────────────────────────────────────────────────────────────
# Load annotations CSV
# ──────────────────────────────────────────────────────────────────────────────
def load_annotations(csv_path: str) -> dict:
    """Returns dict: filename_lower → [{"class":..,"xmin":..,"ymin":..,"xmax":..,"ymax":..}]"""
    annotations = {}
    if not os.path.exists(csv_path):
        return annotations
    try:
        with open(csv_path, newline="", encoding="utf-8") as f:
            reader = csv.DictReader(f)
            for row in reader:
                fn   = row.get("filename", "").strip().lower()
                w    = float(row.get("width",  1))
                h    = float(row.get("height", 1))
                cls  = row.get("class", "unknown").strip().strip('"')
                xmin = float(row.get("xmin", 0)) / w
                ymin = float(row.get("ymin", 0)) / h
                xmax = float(row.get("xmax", 0)) / w
                ymax = float(row.get("ymax", 0)) / h
                annotations.setdefault(fn, []).append(
                    {"class": cls, "xmin": xmin, "ymin": ymin, "xmax": xmax, "ymax": ymax})
    except Exception as e:
        print(f"[predict] Warning: could not load annotations: {e}", file=sys.stderr)
    return annotations


# ──────────────────────────────────────────────────────────────────────────────
# Image preprocessing  (matches naisargi_dip_processing.ipynb)
# ──────────────────────────────────────────────────────────────────────────────
def preprocess(img: np.ndarray) -> np.ndarray:
    gray       = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)
    normalized = cv2.normalize(gray, None, 0, 255, cv2.NORM_MINMAX)
    gaussian   = cv2.GaussianBlur(normalized, (5, 5), 0)
    filtered   = cv2.medianBlur(gaussian, 5)
    return filtered


# ──────────────────────────────────────────────────────────────────────────────
# Feature extraction  (matches naisargi_dip_processing.ipynb)
# ──────────────────────────────────────────────────────────────────────────────
def extract_features(img: np.ndarray) -> dict:
    filtered = preprocess(img)
    h, w     = filtered.shape
    roi      = filtered[int(h*0.3):int(h*0.7), int(w*0.3):int(w*0.7)]

    max_temp = float(np.max(roi))
    avg_temp = float(np.mean(roi))
    std_temp = float(np.std(roi))

    gx       = cv2.Sobel(roi, cv2.CV_64F, 1, 0)
    gy       = cv2.Sobel(roi, cv2.CV_64F, 0, 1)
    gradient = float(np.mean(np.sqrt(gx**2 + gy**2)))

    threshold  = np.percentile(roi, 95)
    hot_pixels = roi[roi >= threshold]
    hotspot    = float(np.mean(hot_pixels)) if len(hot_pixels) > 0 else 0.0

    pixel_var  = float(roi.var())

    return {
        "max_temperature":   max_temp,
        "avg_temperature":   avg_temp,
        "std_temperature":   std_temp,
        "thermal_gradient":  gradient,
        "hotspot_intensity": hotspot,
        "pixel_variance":    pixel_var,
    }


# ──────────────────────────────────────────────────────────────────────────────
# Theshold-based severity (fallback when no annotations & no model)
# ──────────────────────────────────────────────────────────────────────────────
def threshold_detect(features: dict) -> dict:
    mt = features["max_temperature"]
    hs = features["hotspot_intensity"]

    if mt > 200 or hs > 230:
        severity, status = "CRITICAL", "FAULT"
        score = min(1.0, (mt - 150) / 100)
    elif mt > 160 or hs > 190:
        severity, status = "WARNING", "FAULT"
        score = min(0.8, (mt - 120) / 100)
    else:
        severity, status = "NORMAL", "NORMAL"
        score = max(0.0, (mt - 100) / 100)

    return {
        "status":        status,
        "severity":      severity,
        "fault_count":   0,
        "primary_fault": "Overheating" if status == "FAULT" else "None",
        "classes":       "Overheating" if status == "FAULT" else "None",
        "anomaly_score": round(score, 3),
    }


# ──────────────────────────────────────────────────────────────────────────────
# Annotation-based detection
# ──────────────────────────────────────────────────────────────────────────────
def annotation_detect(anns: list) -> dict:
    if not anns:
        return {
            "status": "NORMAL", "severity": "NORMAL",
            "fault_count": 0, "primary_fault": "None",
            "classes": "None", "anomaly_score": 0.0,
        }

    has_hotspot = any("hotspot" in a["class"].lower() for a in anns)
    status      = "FAULT" if has_hotspot else "FAULT"  # any annotation = fault
    severity    = "CRITICAL" if has_hotspot else "WARNING"

    class_counts = {}
    for a in anns:
        class_counts[a["class"]] = class_counts.get(a["class"], 0) + 1
    primary = max(class_counts, key=class_counts.get)

    covered = sum((a["xmax"] - a["xmin"]) * (a["ymax"] - a["ymin"]) for a in anns)
    score   = min(1.0, covered)

    return {
        "status":        status,
        "severity":      severity,
        "fault_count":   len(anns),
        "primary_fault": primary,
        "classes":       ", ".join(sorted(set(a["class"] for a in anns))),
        "anomaly_score": round(score, 3),
    }


# ──────────────────────────────────────────────────────────────────────────────
# Model-based detection (trained sklearn/joblib model)
# ──────────────────────────────────────────────────────────────────────────────
def model_detect(model_path: str, features: dict) -> dict | None:
    try:
        import joblib
        bundle = joblib.load(model_path)
        model   = bundle.get("model")
        scaler  = bundle.get("scaler")
        le      = bundle.get("label_encoder")
        feat_names = bundle.get("features",
                                ["max_temperature","avg_temperature",
                                 "thermal_gradient","hotspot_intensity","pixel_variance"])

        X = np.array([[features.get(f, 0.0) for f in feat_names]])
        if scaler:
            X = scaler.transform(X)

        pred   = model.predict(X)[0]
        proba  = model.predict_proba(X)[0] if hasattr(model, "predict_proba") else [0.5]
        label  = le.inverse_transform([pred])[0] if le else str(pred)
        conf   = float(max(proba))

        status   = "NORMAL" if label == "Normal" else "FAULT"
        severity = label.upper() if label != "Normal" else "NORMAL"

        return {
            "status":        status,
            "severity":      severity,
            "fault_count":   0,
            "primary_fault": "Model: " + label,
            "classes":       label,
            "anomaly_score": round(conf, 3),
        }
    except Exception as e:
        print(f"[predict] Model load/predict failed: {e}", file=sys.stderr)
        return None


# ──────────────────────────────────────────────────────────────────────────────
# Draw bounding boxes on image
# ──────────────────────────────────────────────────────────────────────────────
def draw_boxes(img: np.ndarray, anns: list) -> np.ndarray:
    vis    = img.copy()
    h, w   = vis.shape[:2]
    colors = {
        "hotspot":                       (0, 0, 255),    # Red
        "hotspot and loose connection":  (0, 165, 255),  # Orange
        "breaker":                       (255, 0, 0),    # Blue
    }
    for ann in anns:
        color  = colors.get(ann["class"].lower(), (128, 128, 128))
        x1     = int(ann["xmin"] * w)
        y1     = int(ann["ymin"] * h)
        x2     = int(ann["xmax"] * w)
        y2     = int(ann["ymax"] * h)
        cv2.rectangle(vis, (x1, y1), (x2, y2), color, 3)

        label     = ann["class"]
        font      = cv2.FONT_HERSHEY_SIMPLEX
        (tw, th), _ = cv2.getTextSize(label, font, 0.6, 2)
        ty        = max(y1 - 6, th + 4)
        cv2.rectangle(vis, (x1, ty - th - 4), (x1 + tw, ty + 4), (0, 0, 0), -1)
        cv2.putText(vis, label, (x1, ty), font, 0.6, color, 2)

    return vis


# ──────────────────────────────────────────────────────────────────────────────
# Generate heatmap overlay
# ──────────────────────────────────────────────────────────────────────────────
def make_heatmap(img: np.ndarray) -> np.ndarray:
    gray    = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)
    norm    = cv2.normalize(gray, None, 0, 255, cv2.NORM_MINMAX)
    heatmap = cv2.applyColorMap(norm, cv2.COLORMAP_JET)
    blended = cv2.addWeighted(img, 0.55, heatmap, 0.45, 0)
    return blended


# ──────────────────────────────────────────────────────────────────────────────
# Main
# ──────────────────────────────────────────────────────────────────────────────
def main():
    args = parse_args()

    # ── Load image ────────────────────────────────────────────────────────────
    if not os.path.exists(args.image):
        print(json.dumps({"error": f"Image not found: {args.image}"}))
        sys.exit(1)

    img = cv2.imread(args.image)
    if img is None:
        print(json.dumps({"error": f"Cannot read image: {args.image}"}))
        sys.exit(1)

    filename     = Path(args.image).name.lower()
    panel_id     = args.panel
    
    # Store output image in a separate 'analyzed_images' folder to avoid clashing
    output_dir   = args.output_dir or os.path.join(os.getcwd(), "analyzed_images")
    os.makedirs(output_dir, exist_ok=True)

    # ── Extract features ──────────────────────────────────────────────────────
    features     = extract_features(img)

    # ── Load annotations ──────────────────────────────────────────────────────
    ann_map      = load_annotations(args.annotations)
    anns         = ann_map.get(filename, [])

    # ── Detection strategy priority: annotations → model → threshold ──────────
    if anns:
        det = annotation_detect(anns)
    elif os.path.exists(args.model):
        det = model_detect(args.model, features) or threshold_detect(features)
    else:
        det = threshold_detect(features)

    # ── Draw bounding boxes (or heatmap if no annotations) ───────────────────
    if anns:
        vis = draw_boxes(img, anns)
    else:
        vis = make_heatmap(img)

    annotated_path = os.path.join(output_dir, "annotated_" + Path(args.image).name)
    cv2.imwrite(annotated_path, vis)

    # ── Build output JSON ─────────────────────────────────────────────────────
    result = {
        "status":           det["status"],
        "severity":         det["severity"],
        "panel_id":         panel_id,
        "filename":         Path(args.image).name,
        "fault_count":      det["fault_count"],
        "primary_fault":    det["primary_fault"],
        "classes":          det["classes"],
        "max_temp":         round(features["max_temperature"],   2),
        "avg_temp":         round(features["avg_temperature"],   2),
        "std_temp":         round(features["std_temperature"],   2),
        "thermal_gradient": round(features["thermal_gradient"],  2),
        "hotspot_intensity":round(features["hotspot_intensity"], 2),
        "anomaly_score":    det["anomaly_score"],
        "annotated_image":  annotated_path,
    }

    # Single JSON line to stdout – Java reads this
    print(json.dumps(result))


if __name__ == "__main__":
    try:
        main()
    except Exception:
        err = traceback.format_exc()
        print(json.dumps({"error": err}))
        sys.exit(1)
