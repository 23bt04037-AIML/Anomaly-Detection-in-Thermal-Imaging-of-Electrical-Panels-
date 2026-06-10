package com.example.thermal;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * Calls predict.py as a subprocess and parses its JSON output into a Result.
 *
 * Usage:
 *   Result r = PythonBridgeService.runPython(imageFile, panelId);
 *   if (r != null) { // use result }
 *
 * Java → Python flow:
 *   ProcessBuilder runs: python predict.py --image <path> --panel <id>
 *   Python writes one JSON line to stdout.
 *   Java reads that line and converts to Result.
 */
public class PythonBridgeService {

    private static final Logger LOG = Logger.getLogger(PythonBridgeService.class.getName());

    // Path to predict.py – relative to working directory (project root)
    private static final String SCRIPT_PATH       = "predict.py";
    private static final String ANNOTATIONS_PATH  = "_annotations.csv";

    // How long to wait for Python before giving up (ms)
    private static final long TIMEOUT_MS = 120_000;

    // ──────────────────────────────────────────────────────────────────────────
    /**
     * Run predict.py for a given image file and return a Result.
     * Returns null if Python is unavailable or if the script fails.
     */
    public static Result runPython(File imageFile, String panelId) {
        if (!imageFile.exists()) {
            LOG.warning("Image not found: " + imageFile.getAbsolutePath());
            return null;
        }

        List<String> cmd = buildCommand(imageFile, panelId);
        LOG.info("Running: " + String.join(" ", cmd));

        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(false);          // keep stderr separate
            pb.directory(new File("."));            // run from project root

            Process process = pb.start();

            // Read stdout (JSON) and stderr (logs) in background threads
            StringWriter stdoutCapture = new StringWriter();
            StringWriter stderrCapture = new StringWriter();

            Thread outThread = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) stdoutCapture.write(line);
                } catch (IOException ignored) {}
            });
            Thread errThread = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) stderrCapture.write(line + "\n");
                } catch (IOException ignored) {}
            });
            outThread.start(); errThread.start();

            // Wait for Python with timeout
            boolean finished = process.waitFor(TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroyForcibly();
                LOG.warning("Python timed out after " + TIMEOUT_MS + "ms");
                return null;
            }

            outThread.join(2000); errThread.join(2000);

            String stderr = stderrCapture.toString();
            if (!stderr.isBlank()) {
                LOG.fine("Python stderr:\n" + stderr);
            }

            String stdout = stdoutCapture.toString().trim();
            if (stdout.isEmpty()) {
                LOG.warning("Python produced no output. stderr: " + stderr);
                return null;
            }

            return parseJson(stdout, imageFile.getName(), panelId);

        } catch (Exception e) {
            LOG.warning("Python bridge error: " + e.getMessage());
            return null;
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    /** Build the command list: [python, predict.py, --image, ..., --panel, ...] */
    private static List<String> buildCommand(File imageFile, String panelId) {
        List<String> cmd = new ArrayList<>();

        // Try to find a Python executable
        String python = detectPython();
        cmd.add(python);
        cmd.add(SCRIPT_PATH);
        cmd.add("--image");       cmd.add(imageFile.getAbsolutePath());
        cmd.add("--panel");       cmd.add(panelId);
        cmd.add("--annotations"); cmd.add(ANNOTATIONS_PATH);

        return cmd;
    }

    /** Returns the first available Python executable name. */
    private static String detectPython() {
        String[] candidates = {"python3", "python", "py"};
        for (String py : candidates) {
            try {
                Process p = new ProcessBuilder(py, "--version")
                        .redirectErrorStream(true).start();
                p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS);
                if (p.exitValue() == 0) return py;
            } catch (Exception ignored) {}
        }
        return "python3"; // best guess
    }

    // ──────────────────────────────────────────────────────────────────────────
    /**
     * Minimal JSON parser – extracts known fields from predict.py output.
     * Avoids adding a JSON library dependency.
     */
    private static Result parseJson(String json, String filename, String panelId) {
        try {
            if (json.contains("\"error\"")) {
                LOG.warning("Python returned error: " + json);
                return null;
            }

            String status      = jsonString(json, "status",       "NORMAL");
            String severity    = jsonString(json, "severity",      "NORMAL");
            String primary     = jsonString(json, "primary_fault", "None");
            String classes     = jsonString(json, "classes",       "None");
            double maxTemp     = jsonDouble(json, "max_temp",       0.0);
            double avgTemp     = jsonDouble(json, "avg_temp",       0.0);
            double hotspot     = jsonDouble(json, "hotspot_intensity", 0.0);
            double gradient    = jsonDouble(json, "thermal_gradient",  0.0);
            double stdTemp     = jsonDouble(json, "std_temp",       0.0);
            double score       = jsonDouble(json, "anomaly_score",  0.0);
            int    faultCount  = (int) jsonDouble(json, "fault_count",  0);

            Result result = new Result(status, maxTemp, java.time.LocalDateTime.now(), panelId, score);
            result.setFilename(filename);
            result.setSeverity(severity);
            result.setMaxTemperature(maxTemp);
            result.setAvgTemperature(avgTemp);
            result.setHotspotIntensity(hotspot);
            result.setThermalGradient(gradient);
            result.setStdTemperature(stdTemp);
            result.setFaultCount(faultCount);
            result.setPrimaryFaultType(primary);
            result.setClassesStr(classes);

            // Annotated image path – Java can show this in resultImageView
            String annotatedPath = jsonString(json, "annotated_image", "");
            if (!annotatedPath.isEmpty()) {
                java.io.File af = new java.io.File(annotatedPath);
                if (af.exists()) {
                    // Store path in a marker class on result for DashboardController to pick up
                    result.setAnnotatedImagePath(annotatedPath);
                }
            }

            LOG.info(String.format("[Python] %s – %s (faults=%d, score=%.2f)",
                    filename, severity, faultCount, score));
            return result;

        } catch (Exception e) {
            LOG.warning("JSON parse error: " + e.getMessage() + "  JSON was: " + json);
            return null;
        }
    }

    // ── Tiny JSON helpers ──────────────────────────────────────────────────────
    private static String jsonString(String json, String key, String def) {
        String pattern = "\"" + key + "\"";
        int ki = json.indexOf(pattern);
        if (ki < 0) return def;
        int colon = json.indexOf(':', ki + pattern.length());
        if (colon < 0) return def;
        int q1 = json.indexOf('"', colon + 1);
        if (q1 < 0) return def;
        int q2 = json.indexOf('"', q1 + 1);
        if (q2 < 0) return def;
        return json.substring(q1 + 1, q2);
    }

    private static double jsonDouble(String json, String key, double def) {
        String pattern = "\"" + key + "\"";
        int ki = json.indexOf(pattern);
        if (ki < 0) return def;
        int colon = json.indexOf(':', ki + pattern.length());
        if (colon < 0) return def;
        // Skip whitespace
        int start = colon + 1;
        while (start < json.length() && (json.charAt(start) == ' ' || json.charAt(start) == '\t')) start++;
        int end = start;
        while (end < json.length() && "0123456789.-Ee+".indexOf(json.charAt(end)) >= 0) end++;
        if (start == end) return def;
        try { return Double.parseDouble(json.substring(start, end)); }
        catch (NumberFormatException e) { return def; }
    }
}
