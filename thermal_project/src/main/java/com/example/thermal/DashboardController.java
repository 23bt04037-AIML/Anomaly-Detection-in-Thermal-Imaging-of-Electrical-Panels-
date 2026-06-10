package com.example.thermal;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.time.format.DateTimeFormatter;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;

import javafx.stage.FileChooser;
import javafx.stage.Stage;

public class DashboardController {

    // ── Top bar ────────────────────────────────────────────────────────────
    @FXML private Label  userLabel;
    @FXML private Button adminBtn;
    @FXML private Label  totalLabel;
    @FXML private Label  criticalLabel;
    @FXML private Label  warningLabel;
    @FXML private Label  normalLabel;

    // ── Input ──────────────────────────────────────────────────────────────
    @FXML private TextField       panelIdField;
    @FXML private Button          uploadButton;
    @FXML private Button          processButton;
    @FXML private ProgressIndicator loadingSpinner;

    // ── Images ─────────────────────────────────────────────────────────────
    @FXML private ImageView originalImageView;
    @FXML private ImageView resultImageView;

    // ── Result display ─────────────────────────────────────────────────────
    @FXML private Label statusLabel;
    @FXML private Label severityLabel;
    @FXML private Label filenameLabel;
    @FXML private Label maxTempLabel;
    @FXML private Label avgTempLabel;
    @FXML private Label hotspotIntensityLabel;
    @FXML private Label thermalGradientLabel;
    @FXML private Label stdTemperatureLabel;

    // ── History table ──────────────────────────────────────────────────────
    @FXML private TableView<Result>              historyTable;
    @FXML private TableColumn<Result, String>    panelIdColumn;
    @FXML private TableColumn<Result, String>    filenameColumn;
    @FXML private TableColumn<Result, String>    statusColumn;
    @FXML private TableColumn<Result, Double>    temperatureColumn;
    @FXML private TableColumn<Result, String>    timeColumn;
    @FXML private Label                          recordCountLabel;

    // ── Action buttons ─────────────────────────────────────────────────────
    @FXML private Button clearLogButton;
    @FXML private Button exportButton;
    @FXML private Button reportButton;

    private final ObservableList<Result> results = FXCollections.observableArrayList();
    private File selectedImageFile;
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // ══════════════════════════════════════════════════════════════════════
    @FXML
    public void initialize() {
        // Show logged-in user
        User user = Main.getCurrentUser();
        if (user != null) {
            userLabel.setText("👤 " + user.getUsername() + "  [" + user.getRole() + "]");
            if (!user.isAdmin()) adminBtn.setVisible(false);
        }

        // Table columns
        panelIdColumn.setCellValueFactory(c ->
                new javafx.beans.property.SimpleStringProperty(c.getValue().getPanelId()));
        filenameColumn.setCellValueFactory(c ->
                new javafx.beans.property.SimpleStringProperty(c.getValue().getFilename()));
        statusColumn.setCellValueFactory(c ->
                new javafx.beans.property.SimpleStringProperty(c.getValue().getSeverity()));
        temperatureColumn.setCellValueFactory(c ->
                new javafx.beans.property.SimpleDoubleProperty(c.getValue().getMaxTemperature()).asObject());
        timeColumn.setCellValueFactory(c ->
                new javafx.beans.property.SimpleStringProperty(
                        c.getValue().getTime() != null ? c.getValue().getTime().format(FMT) : ""));

        // Color-code severity column
        statusColumn.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(String sev, boolean empty) {
                super.updateItem(sev, empty);
                if (empty || sev == null) { setText(null); setStyle(""); return; }
                setText(sev);
                String color = switch (sev.toUpperCase()) {
                    case "CRITICAL" -> "#f85149";
                    case "WARNING"  -> "#f0883e";
                    default         -> "#3fb950";
                };
                setStyle("-fx-text-fill:" + color + "; -fx-font-weight:bold; -fx-font-family:'Consolas';");
            }
        });

        historyTable.setItems(results);
        results.addListener((javafx.collections.ListChangeListener<Result>) c ->
                recordCountLabel.setText(String.valueOf(results.size())));

        // Load history from DB for this user
        loadHistoryFromDB();
        updateSummaryCards();

        // Allow Enter key on panelIdField to trigger process
        panelIdField.setOnAction(e -> { if (!processButton.isDisabled()) handleProcessImage(); });

        // Listen for Panel ID changes to enable/disable Analyze button
        panelIdField.textProperty().addListener((obs, oldVal, newVal) -> {
            processButton.setDisable(selectedImageFile == null || newVal.trim().isEmpty());
        });
    }

    // ══════════════════════════════════════════════════════════════════════
    @FXML
    private void handleUploadImage() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Select Thermal Image");
        fc.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg", "*.bmp", "*.tiff"));
        selectedImageFile = fc.showOpenDialog(null);
        if (selectedImageFile != null) {
            Image image = new Image(selectedImageFile.toURI().toString());
            originalImageView.setImage(image);
            resultImageView.setImage(null);
            filenameLabel.setText("📂 " + selectedImageFile.getName());
            processButton.setDisable(panelIdField.getText().trim().isEmpty());
        }
    }

    @FXML
    private void handleProcessImage() {
        String panelId = panelIdField.getText().trim();
        if (selectedImageFile == null || panelId.isEmpty()) {
            showAlert("Error", "Please select an image and enter a Panel ID.");
            return;
        }

        loadingSpinner.setVisible(true);
        uploadButton.setDisable(true);
        processButton.setDisable(true);
        panelIdField.setDisable(true);

        Task<Result> task = new Task<>() {
            @Override
            protected Result call() {
                try {
                    // Use Python bridge for ML prediction
                    Result result = PythonBridgeService.runPython(selectedImageFile, panelId);

                    if (result != null) {
                        String annPath = result.getAnnotatedImagePath();
                        if (annPath != null && !annPath.isEmpty()) {
                            File f = new File(annPath);
                            if (f.exists()) {
                                Image img = new Image(f.toURI().toString());
                                Platform.runLater(() -> resultImageView.setImage(img));
                            } else {
                                Platform.runLater(() -> resultImageView.setImage(originalImageView.getImage()));
                            }
                        } else {
                            Platform.runLater(() -> resultImageView.setImage(originalImageView.getImage()));
                        }
                        return result;
                    }

                    // Fallback if Python script fails or returns null
                    if (Main.isOpenCVLoaded()) {
                        org.opencv.core.Mat src = ImageUtils.matFromFile(selectedImageFile.getAbsolutePath());
                        if (src == null || src.empty()) return generateMockResult(panelId);

                        result = AnomalyDetector.detect(src, selectedImageFile.getName(), panelId);

                        org.opencv.core.Mat annotated = ImageProcessor.drawAnnotations(src, selectedImageFile.getName());
                        Platform.runLater(() -> resultImageView.setImage(ImageUtils.matToImage(annotated)));

                        src.release(); annotated.release();
                        return result;
                    }
                } catch (Exception e) {
                    System.err.println("Processing error: " + e.getMessage());
                }
                return generateMockResult(panelId);
            }
        };

        task.setOnSucceeded(e -> {
            Result result = task.getValue();
            updateUI(result);
            results.add(0, result);          // newest first

            // Save to DB
            User user = Main.getCurrentUser();
            if (user != null) {
                DetectionDAO.saveDetection(result, user.getId());
            }
            updateSummaryCards();

            if (!"NORMAL".equalsIgnoreCase(result.getSeverity())) {
                showAlert("⚠ Anomaly Detected",
                        "Panel: " + result.getPanelId() +
                        "\nSeverity: " + result.getSeverity() +
                        "\nFaults: " + result.getFaultCount() +
                        "\nPrimary Fault: " + result.getPrimaryFaultType());
            }
            resetControls();
        });

        task.setOnFailed(e -> {
            showAlert("Processing Failed", "Error: " + task.getException().getMessage());
            resetControls();
        });

        new Thread(task, "image-processing").start();
    }

    // ══════════════════════════════════════════════════════════════════════
    private Result generateMockResult(String panelId) {
        Result r = new Result("NORMAL", 45.0, java.time.LocalDateTime.now(), panelId, 0.1);
        r.setFilename(selectedImageFile != null ? selectedImageFile.getName() : "unknown.jpg");
        r.setSeverity("NORMAL");
        r.setFaultCount(0);
        r.setPrimaryFaultType("None");
        Platform.runLater(() -> resultImageView.setImage(originalImageView.getImage()));
        return r;
    }

    private void updateUI(Result result) {
        String sev = result.getSeverity().toUpperCase();
        statusLabel.setText("STATUS: " + sev);
        String borderColor = switch (sev) {
            case "CRITICAL" -> "#f85149";
            case "WARNING"  -> "#f0883e";
            default         -> "#3fb950";
        };
        statusLabel.setStyle("-fx-text-fill:" + borderColor +
                "; -fx-font-size:14; -fx-font-weight:bold; -fx-font-family:'Consolas';" +
                "-fx-padding:8 16; -fx-background-color:#0d1117;" +
                "-fx-border-color:" + borderColor + "; -fx-border-width:1; -fx-border-radius:2;");

        if (severityLabel != null)
            severityLabel.setText("Severity: " + sev);
        if (filenameLabel != null)
            filenameLabel.setText("📂 " + result.getFilename());
        if (maxTempLabel != null)
            maxTempLabel.setText("🌡 Max Temp: " + String.format("%.1f°C", result.getMaxTemperature()));
        if (avgTempLabel != null)
            avgTempLabel.setText("📊 Avg Temp: " + String.format("%.1f°C", result.getAvgTemperature()));
        if (hotspotIntensityLabel != null)
            hotspotIntensityLabel.setText("🚨 Faults: " + result.getFaultCount() + " (" + result.getPrimaryFaultType() + ")");
        if (thermalGradientLabel != null)
            thermalGradientLabel.setText("🔎 Classes: " + result.getDetectedClassesSummary());
        if (stdTemperatureLabel != null)
            stdTemperatureLabel.setText("📈 Confidence: " + String.format("%.1f%%", result.getAnomalyScore() * 100));
    }

    private void loadHistoryFromDB() {
        User user = Main.getCurrentUser();
        if (user == null || !DatabaseManager.isAvailable()) return;
        java.util.List<Result> dbResults = DetectionDAO.getDetectionsByUser(user.getId());
        results.setAll(dbResults);
    }

    private void updateSummaryCards() {
        User user = Main.getCurrentUser();
        if (user == null) return;
        int[] stats = DatabaseManager.isAvailable()
                ? DetectionDAO.getSummaryStats(user.getId())
                : computeLocalStats();
        if (totalLabel    != null) totalLabel.setText(String.valueOf(stats[0]));
        if (criticalLabel != null) criticalLabel.setText(String.valueOf(stats[1]));
        if (warningLabel  != null) warningLabel.setText(String.valueOf(stats[2]));
        if (normalLabel   != null) normalLabel.setText(String.valueOf(stats[3]));
    }

    private int[] computeLocalStats() {
        int[] s = {results.size(), 0, 0, 0};
        for (Result r : results) {
            switch (r.getSeverity().toUpperCase()) {
                case "CRITICAL" -> s[1]++;
                case "WARNING"  -> s[2]++;
                default         -> s[3]++;
            }
        }
        return s;
    }

    private void resetControls() {
        loadingSpinner.setVisible(false);
        uploadButton.setDisable(false);
        processButton.setDisable(false);
        panelIdField.setDisable(false);
    }

    // ══════════════════════════════════════════════════════════════════════
    @FXML
    private void handleClearLog() {
        results.clear();
        updateSummaryCards();
    }

    @FXML
    private void handleExportCSV() {
        if (results.isEmpty()) { showAlert("Export", "No records to export."); return; }
        FileChooser fc = new FileChooser();
        fc.setTitle("Export History");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files", "*.csv"));
        File file = fc.showSaveDialog(null);
        if (file == null) return;
        try (FileWriter writer = new FileWriter(file)) {
            writer.write("Panel ID,Filename,Severity,Fault Count,Primary Fault,Max Temp (C),Avg Temp (C),Anomaly Score,Timestamp\n");
            for (Result r : results) {
                writer.write(String.format("%s,%s,%s,%d,%s,%.1f,%.1f,%.3f,%s\n",
                        r.getPanelId(), r.getFilename(), r.getSeverity(),
                        r.getFaultCount(), r.getPrimaryFaultType(),
                        r.getMaxTemperature(), r.getAvgTemperature(), r.getAnomalyScore(),
                        r.getTime() != null ? r.getTime().format(FMT) : ""));
            }
            showAlert("Export Success", "Exported " + results.size() + " records to:\n" + file.getAbsolutePath());
        } catch (IOException ex) {
            showAlert("Export Error", "Failed: " + ex.getMessage());
        }
    }

    @FXML
    private void handleExportReport() {
        if (results.isEmpty()) { showAlert("Report", "No detections to report."); return; }
        FileChooser fc = new FileChooser();
        fc.setTitle("Save HTML Report");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("HTML Reports", "*.html"));
        File file = fc.showSaveDialog(null);
        if (file == null) return;
        try {
            ReportGenerator.generateHTMLReport(new java.util.ArrayList<>(results), file);
            showAlert("Report Generated", "HTML report saved to:\n" + file.getAbsolutePath());
        } catch (IOException e) {
            showAlert("Report Error", "Failed: " + e.getMessage());
        }
    }

    @FXML
    private void handleOpenAdmin() {
        if (Main.getCurrentUser() == null || !Main.getCurrentUser().isAdmin()) {
            showAlert("Access Denied", "Admin privileges required.");
            return;
        }
        try {
            Stage adminStage = new Stage();
            Main.showAdmin(adminStage);
        } catch (Exception e) {
            showAlert("Error", "Could not open admin panel: " + e.getMessage());
        }
    }

    @FXML
    private void handleLogout() {
        Main.setCurrentUser(null);
        try {
            Stage stage = (Stage) uploadButton.getScene().getWindow();
            Main.showLogin(stage);
        } catch (Exception e) {
            showAlert("Error", "Logout failed: " + e.getMessage());
        }
    }

    private void showAlert(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
