package com.example.thermal;

import org.opencv.core.Mat;

/**
 * Input validation utilities.
 *
 * BUG FIX (original): isValidPanelId() uppercased the ID then compared against
 * a Set containing mixed-case values ("Panel-A1"), causing every validation
 * to fail. Fixed: use regex only (case-insensitive).
 */
public class Validator {

    // Panel ID pattern: Panel-<one letter><one or more digits>
    // Case-insensitive, e.g. panel-a1, PANEL-B12, Panel-X10  →  all valid
    private static final java.util.regex.Pattern PANEL_ID_PATTERN =
            java.util.regex.Pattern.compile("(?i)^PANEL-[A-Z]\\d+$");

    public static boolean isValidPanelId(String panelId) {
        if (panelId == null || panelId.trim().isEmpty()) return false;
        return PANEL_ID_PATTERN.matcher(panelId.trim()).matches();
    }

    public static String getPanelIdError(String panelId) {
        return "Invalid Panel ID '" + panelId +
               "'.\nFormat must be: Panel-<Letter><Number(s)>\n" +
               "Examples: Panel-A1, Panel-B2, Panel-X10";
    }

    /**
     * Validates that the image Mat is non-null, non-empty, and meets minimum
     * size requirements (at least 64×64 pixels).
     */
    public static ValidationResult validateImage(Mat image, String filename) {
        if (image == null || image.empty()) {
            return ValidationResult.invalid("Image is empty or could not be read: " + filename);
        }
        if (image.width() < 64 || image.height() < 64) {
            return ValidationResult.invalid(
                    "Image too small (" + image.width() + "×" + image.height() +
                    "). Minimum size is 64×64 pixels.");
        }
        return ValidationResult.valid();
    }
}
