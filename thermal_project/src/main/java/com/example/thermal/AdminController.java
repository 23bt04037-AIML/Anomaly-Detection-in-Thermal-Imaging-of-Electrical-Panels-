package com.example.thermal;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class AdminController {

    @FXML private TableView<User>    usersTable;
    @FXML private TableColumn<User, Integer> userIdCol;
    @FXML private TableColumn<User, String>  userNameCol;
    @FXML private TableColumn<User, String>  userRoleCol;
    @FXML private TableColumn<User, String>  userCreatedCol;
    @FXML private TableColumn<User, String>  userLastLoginCol;
    @FXML private TextField     newUsername;
    @FXML private PasswordField newPassword;
    @FXML private ComboBox<String> newRole;
    @FXML private Label         userMsg;

    @FXML private TableView<Result> detectionsTable;
    @FXML private TableColumn<Result, String>  detPanelCol;
    @FXML private TableColumn<Result, String>  detFileCol;
    @FXML private TableColumn<Result, String>  detSevCol;
    @FXML private TableColumn<Result, Integer> detFaultCol;
    @FXML private TableColumn<Result, String>  detPrimaryCol;
    @FXML private TableColumn<Result, String>  detTimeCol;

    private final ObservableList<User>   usersList      = FXCollections.observableArrayList();
    private final ObservableList<Result> detectionsList = FXCollections.observableArrayList();
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @FXML
    public void initialize() {
        userIdCol.setCellValueFactory(c ->
                new javafx.beans.property.SimpleIntegerProperty(c.getValue().getId()).asObject());
        userNameCol.setCellValueFactory(c ->
                new javafx.beans.property.SimpleStringProperty(c.getValue().getUsername()));
        userRoleCol.setCellValueFactory(c ->
                new javafx.beans.property.SimpleStringProperty(c.getValue().getRole()));
        userCreatedCol.setCellValueFactory(c -> {
            var dt = c.getValue().getCreatedAt();
            return new javafx.beans.property.SimpleStringProperty(dt != null ? dt.format(FMT) : "—");
        });
        userLastLoginCol.setCellValueFactory(c -> {
            var dt = c.getValue().getLastLogin();
            return new javafx.beans.property.SimpleStringProperty(dt != null ? dt.format(FMT) : "Never");
        });
        newRole.setItems(FXCollections.observableArrayList("user", "admin"));
        newRole.setValue("user");
        usersTable.setItems(usersList);

        detPanelCol.setCellValueFactory(c ->
                new javafx.beans.property.SimpleStringProperty(c.getValue().getPanelId()));
        detFileCol.setCellValueFactory(c ->
                new javafx.beans.property.SimpleStringProperty(c.getValue().getFilename()));
        detSevCol.setCellValueFactory(c ->
                new javafx.beans.property.SimpleStringProperty(c.getValue().getSeverity()));
        detFaultCol.setCellValueFactory(c ->
                new javafx.beans.property.SimpleIntegerProperty(c.getValue().getFaultCount()).asObject());
        detPrimaryCol.setCellValueFactory(c ->
                new javafx.beans.property.SimpleStringProperty(c.getValue().getPrimaryFaultType()));
        detTimeCol.setCellValueFactory(c -> {
            var dt = c.getValue().getTime();
            return new javafx.beans.property.SimpleStringProperty(dt != null ? dt.format(FMT) : "—");
        });
        detSevCol.setCellFactory(col -> new TableCell<>() {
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
        detectionsTable.setItems(detectionsList);
        loadData();
    }

    private void loadData() {
        usersList.setAll(UserDAO.getAllUsers());
        List<Result> dets = DetectionDAO.getAllDetections();
        detectionsList.setAll(dets);
    }

    @FXML
    private void handleAddUser() {
        String u = newUsername.getText().trim();
        String p = newPassword.getText();
        String r = newRole.getValue();
        userMsg.setText("");
        if (u.isEmpty() || p.isEmpty()) { userMsg.setText("Username and password required."); return; }
        if (u.length() < 3)            { userMsg.setText("Username min 3 chars."); return; }
        if (p.length() < 6)            { userMsg.setText("Password min 6 chars."); return; }
        if (UserDAO.usernameExists(u)) { userMsg.setText("Username already taken."); return; }
        if (UserDAO.register(u, p, r)) {
            userMsg.setStyle("-fx-text-fill:#3fb950; -fx-font-size:11; -fx-font-family:'Consolas';");
            userMsg.setText("User added: " + u);
            newUsername.clear(); newPassword.clear();
            loadData();
        } else {
            userMsg.setStyle("-fx-text-fill:#f85149; -fx-font-size:11; -fx-font-family:'Consolas';");
            userMsg.setText("Failed to add user.");
        }
    }

    @FXML private void handleDeleteUser() {
        User sel = usersTable.getSelectionModel().getSelectedItem();
        if (sel == null) { alert("Select a user first."); return; }
        if (Main.getCurrentUser() != null && sel.getId() == Main.getCurrentUser().getId()) {
            alert("Cannot delete yourself."); return;
        }
        if (confirm("Delete user '" + sel.getUsername() + "'?")) {
            UserDAO.deleteUser(sel.getId()); loadData();
        }
    }

    @FXML private void handleDeleteDetection() {
        alert("Detection deletion not implemented in this view.\nUse Export + clear manually.");
    }

    @FXML private void handleRefresh() { loadData(); }

    @FXML private void handleExportAll() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Export All Detections");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV", "*.csv"));
        File file = fc.showSaveDialog(detectionsTable.getScene().getWindow());
        if (file == null) return;
        try (FileWriter fw = new FileWriter(file)) {
            fw.write("Panel,Filename,Severity,FaultCount,PrimaryFault,MaxTemp,AvgTemp,AnomalyScore,Time\n");
            for (Result r : detectionsList) {
                fw.write(String.format("%s,%s,%s,%d,%s,%.1f,%.1f,%.3f,%s\n",
                        r.getPanelId(), r.getFilename(), r.getSeverity(),
                        r.getFaultCount(), r.getPrimaryFaultType(),
                        r.getMaxTemperature(), r.getAvgTemperature(), r.getAnomalyScore(),
                        r.getTime() != null ? r.getTime().format(FMT) : ""));
            }
            alert("Exported " + detectionsList.size() + " records to:\n" + file.getAbsolutePath());
        } catch (IOException e) { alert("Export failed: " + e.getMessage()); }
    }

    @FXML private void handleClose() {
        ((Stage) usersTable.getScene().getWindow()).close();
    }

    private void alert(String msg) {
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.setHeaderText(null); a.setContentText(msg); a.showAndWait();
    }

    private boolean confirm(String msg) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION);
        a.setHeaderText(null); a.setContentText(msg);
        return a.showAndWait().filter(b -> b == ButtonType.OK).isPresent();
    }
}
