package com.example.thermal;

import java.time.LocalDateTime;

public class AnomalyDetector {

    /**
     * Legacy threshold-based detection (deprecated)
     */
    @Deprecated
    public static Result detect(ThermalFeatures features, String panelId) {
        String severity;
        if (features.getMaxTemperature() > 80 || features.getHotspotIntensity() > 200) {
            severity = "CRITICAL";
        } else if (features.getMaxTemperature() > 60) {
            severity = "WARNING";
        } else {
            severity = "NORMAL";
        }

        String status = "NORMAL".equals(severity) ? "NORMAL" : "FAULT";

        double anomalyScore = Math.max(0, Math.min(1,
                (features.getMaxTemperature() - 40) / 60.0 * 0.6 +
                        features.getHotspotIntensity() / 300.0 * 0.4));

        Result result = new Result(status, features.getMaxTemperature(), LocalDateTime.now(), panelId, anomalyScore);
        result.setSeverity(severity);
        result.setMaxTemperature(features.getMaxTemperature());
        result.setAvgTemperature(features.getAvgTemperature());
        result.setHotspotIntensity(features.getHotspotIntensity());
        result.setThermalGradient(features.getThermalGradient());
        result.setStdTemperature(features.getStdTemperature());

        return result;
    }

    /**
     * New annotation-based detection
     */
    public static Result detect(org.opencv.core.Mat image, String filename, String panelId) {
        return AnnotationDetectionService.detect(image, filename, panelId);
    }
}
