package com.example.thermal;

import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class LoginController {

    @FXML private TextField     loginUsername;
    @FXML private PasswordField loginPassword;
    @FXML private Label         loginError;

    @FXML private TextField     regUsername;
    @FXML private PasswordField regPassword;
    @FXML private PasswordField regConfirm;
    @FXML private Label         regError;

    @FXML private VBox    loginPane;
    @FXML private VBox    registerPane;
    @FXML private Button  loginTabBtn;
    @FXML private Button  registerTabBtn;

    @FXML private Label dbStatusDot;
    @FXML private Label dbStatusLabel;

    @FXML
    public void initialize() {
        // Show DB connection status
        if (DatabaseManager.isAvailable()) {
            dbStatusDot.setStyle("-fx-text-fill:#3fb950; -fx-font-size:14;");
            dbStatusLabel.setText("Database: Connected");
        } else {
            dbStatusDot.setStyle("-fx-text-fill:#f85149; -fx-font-size:14;");
            dbStatusLabel.setText("Database: Offline (using default account)");
        }

        // Allow Enter key to submit login
        loginPassword.setOnAction(e -> handleLogin());
    }

    @FXML
    private void showLoginTab() {
        loginPane.setVisible(true);   loginPane.setManaged(true);
        registerPane.setVisible(false); registerPane.setManaged(false);
        loginTabBtn.setStyle("-fx-background-color:#00fff5; -fx-text-fill:#0d1117; -fx-font-weight:bold; -fx-border-radius:0; -fx-background-radius:0; -fx-padding:10;");
        registerTabBtn.setStyle("-fx-background-color:#21262d; -fx-text-fill:#8b949e; -fx-font-weight:bold; -fx-border-radius:0; -fx-background-radius:0; -fx-padding:10;");
    }

    @FXML
    private void showRegisterTab() {
        loginPane.setVisible(false);   loginPane.setManaged(false);
        registerPane.setVisible(true); registerPane.setManaged(true);
        registerTabBtn.setStyle("-fx-background-color:#00fff5; -fx-text-fill:#0d1117; -fx-font-weight:bold; -fx-border-radius:0; -fx-background-radius:0; -fx-padding:10;");
        loginTabBtn.setStyle("-fx-background-color:#21262d; -fx-text-fill:#8b949e; -fx-font-weight:bold; -fx-border-radius:0; -fx-background-radius:0; -fx-padding:10;");
    }

    @FXML
    private void handleLogin() {
        String user = loginUsername.getText().trim();
        String pass = loginPassword.getText();
        loginError.setText("");

        if (user.isEmpty() || pass.isEmpty()) {
            loginError.setText("⚠ Please enter username and password.");
            return;
        }

        User loggedIn = UserDAO.login(user, pass);
        if (loggedIn == null) {
            loginError.setText("✗ Invalid username or password.");
            loginPassword.clear();
            return;
        }

        Main.setCurrentUser(loggedIn);
        try {
            Stage stage = (Stage) loginUsername.getScene().getWindow();
            Main.showDashboard(stage);
        } catch (Exception e) {
            loginError.setText("Error opening dashboard: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @FXML
    private void handleRegister() {
        String user    = regUsername.getText().trim();
        String pass    = regPassword.getText();
        String confirm = regConfirm.getText();
        regError.setText("");

        if (user.isEmpty() || pass.isEmpty()) {
            regError.setText("⚠ All fields are required."); return;
        }
        if (user.length() < 3) {
            regError.setText("⚠ Username must be at least 3 characters."); return;
        }
        if (pass.length() < 6) {
            regError.setText("⚠ Password must be at least 6 characters."); return;
        }
        if (!pass.equals(confirm)) {
            regError.setText("⚠ Passwords do not match."); return;
        }
        if (!DatabaseManager.isAvailable()) {
            regError.setText("⚠ Database offline – cannot register."); return;
        }
        if (UserDAO.usernameExists(user)) {
            regError.setText("⚠ Username already taken."); return;
        }

        boolean ok = UserDAO.register(user, pass, "user");
        if (ok) {
            regError.setStyle("-fx-text-fill:#3fb950; -fx-font-size:12; -fx-font-family:'Consolas';");
            regError.setText("✓ Account created! You can now login.");
            regUsername.clear(); regPassword.clear(); regConfirm.clear();
        } else {
            regError.setText("✗ Registration failed. Try again.");
        }
    }
}
