#!/usr/bin/env python3
"""
train_model.py  –  Train and save the Random Forest anomaly detection model
============================================================================
Run this once after you have processed your dataset with naisargi_dip_processing.ipynb
(which produces features.csv and the processed image folders).

Usage:
    python train_model.py --features features.csv --output thermal_model.pkl

The saved model bundle (thermal_model.pkl) will be auto-loaded by predict.py.

Requirements:
    pip install scikit-learn numpy pandas joblib opencv-python
"""

import argparse
import os
import sys

import numpy as np
import pandas as pd
import joblib

from sklearn.ensemble         import RandomForestClassifier
from sklearn.preprocessing    import StandardScaler, LabelEncoder
from sklearn.model_selection  import train_test_split, cross_val_score
from sklearn.metrics          import classification_report, accuracy_score


# ──────────────────────────────────────────────────────────────────────────────
FEATURE_COLS = [
    "max_temperature",
    "avg_temperature",
    "thermal_gradient",
    "hotspot_intensity",
    "pixel_variance",
]

RENAME_MAP = {
    "Image":               "image_name",
    "Max_Temp":            "max_temperature",
    "Max_Temperature":     "max_temperature",
    "Avg_Temp":            "avg_temperature",
    "Average_Temperature": "avg_temperature",
    "Std_Temp":            "std_temperature",
    "Std_Temperature":     "std_temperature",
    "Gradient":            "thermal_gradient",
    "Thermal_Gradient":    "thermal_gradient",
    "Hotspot":             "hotspot_intensity",
    "Hotspot_Intensity":   "hotspot_intensity",
}
# ──────────────────────────────────────────────────────────────────────────────


def parse_args():
    p = argparse.ArgumentParser(description="Train thermal anomaly detection model")
    p.add_argument("--features", default="features.csv", help="Path to features CSV")
    p.add_argument("--output",   default="thermal_model.pkl", help="Output model file (.pkl)")
    p.add_argument("--augment",  type=int, default=50, help="Augmentation samples per class")
    p.add_argument("--trees",    type=int, default=200, help="Number of RF estimators")
    return p.parse_args()


def classify_severity(row, max_mean, max_std, hs_mean):
    if row["max_temperature"] > max_mean + max_std or row["hotspot_intensity"] > hs_mean * 1.15:
        return "Critical"
    elif row["max_temperature"] > max_mean or row["hotspot_intensity"] > hs_mean:
        return "Warning"
    return "Normal"


def augment_class(df, label, features, n=50, noise=0.05):
    rows = df[df["severity"] == label][features].values
    if len(rows) == 0:
        return pd.DataFrame()
    idx   = np.random.choice(len(rows), n, replace=True)
    noise_arr = np.random.normal(0, noise, (n, len(features)))
    aug   = rows[idx] + noise_arr * np.abs(rows[idx])
    adf   = pd.DataFrame(aug, columns=features)
    adf["severity"] = label
    return adf


def main():
    args = parse_args()
    np.random.seed(42)

    # ── Load CSV ──────────────────────────────────────────────────────────────
    if not os.path.exists(args.features):
        print(f"ERROR: Features CSV not found: {args.features}")
        print("Run naisargi_dip_processing.ipynb first to generate features.csv")
        sys.exit(1)

    df = pd.read_csv(args.features)
    df.columns = [c.strip() for c in df.columns]
    df = df.rename(columns=RENAME_MAP)
    print(f"Loaded {len(df)} rows from {args.features}")

    # Add pixel_variance if missing (requires preprocessed images)
    if "pixel_variance" not in df.columns:
        print("Note: 'pixel_variance' column not found – using hotspot_intensity as proxy")
        df["pixel_variance"] = df["hotspot_intensity"]

    # Check all feature columns exist
    available = [c for c in FEATURE_COLS if c in df.columns]
    if len(available) < 3:
        print(f"ERROR: Not enough feature columns. Found: {df.columns.tolist()}")
        sys.exit(1)
    feature_cols = available
    print(f"Using features: {feature_cols}")

    # ── Label severity ────────────────────────────────────────────────────────
    max_mean = df["max_temperature"].mean()
    max_std  = df["max_temperature"].std()
    hs_mean  = df["hotspot_intensity"].mean()
    df["severity"] = df.apply(
        lambda row: classify_severity(row, max_mean, max_std, hs_mean), axis=1)

    print(f"\nSeverity distribution:\n{df['severity'].value_counts()}")

    # ── Augmentation ──────────────────────────────────────────────────────────
    aug_dfs = [df[feature_cols + ["severity"]]]
    for label in ["Normal", "Warning", "Critical"]:
        aug_dfs.append(augment_class(df, label, feature_cols, n=args.augment))
    train_df = pd.concat(aug_dfs, ignore_index=True).dropna()
    print(f"\nTraining set size (with augmentation): {len(train_df)}")

    # ── Encode + scale ────────────────────────────────────────────────────────
    le      = LabelEncoder()
    y       = le.fit_transform(train_df["severity"])
    X_raw   = train_df[feature_cols].values

    scaler  = StandardScaler()
    X       = scaler.fit_transform(X_raw)

    X_train, X_test, y_train, y_test = train_test_split(
        X, y, test_size=0.25, random_state=42, stratify=y)

    # ── Train ─────────────────────────────────────────────────────────────────
    print(f"\nTraining Random Forest ({args.trees} trees)...")
    model = RandomForestClassifier(
        n_estimators=args.trees, random_state=42, max_depth=8, n_jobs=-1)
    model.fit(X_train, y_train)

    y_pred = model.predict(X_test)
    acc    = accuracy_score(y_test, y_pred)
    cv     = cross_val_score(model, X, y, cv=5)

    print(f"\n{'='*50}")
    print(f"  Test Accuracy    : {acc*100:.2f}%")
    print(f"  CV Accuracy      : {cv.mean()*100:.2f}% ± {cv.std()*100:.2f}%")
    print(f"\n{classification_report(y_test, y_pred, target_names=le.classes_)}")
    print("="*50)

    # ── Feature importance ────────────────────────────────────────────────────
    importances = sorted(
        zip(feature_cols, model.feature_importances_),
        key=lambda x: x[1], reverse=True)
    print("\nFeature importances:")
    for feat, imp in importances:
        bar = "#" * int(imp * 40)
        print(f"  {feat:25s} {bar} {imp:.3f}")

    # ── Save model bundle ────────────────────────────────────────────────────
    bundle = {
        "model":         model,
        "scaler":        scaler,
        "label_encoder": le,
        "features":      feature_cols,
        "accuracy":      acc,
        "cv_mean":       cv.mean(),
    }
    joblib.dump(bundle, args.output)
    print(f"\n✅ Model saved to: {args.output}")
    print(f"   Use --model {args.output} with predict.py")


if __name__ == "__main__":
    main()
