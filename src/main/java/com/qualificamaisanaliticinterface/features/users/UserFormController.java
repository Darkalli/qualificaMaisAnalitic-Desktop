package com.qualificamaisanaliticinterface.features.users;

import com.qualificamaisanaliticinterface.api.ApiException;
import com.qualificamaisanaliticinterface.utils.FormValidation;
import com.qualificamaisanaliticinterface.features.enuns.UserRole;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletionException;


public class UserFormController {
    private final FormValidation validation = new FormValidation();

    private final UserService userService;
    private boolean passwordVisibility;
    private Runnable onAdded;

    public UserFormController() {
        this(new UserService());
    }

    UserFormController(UserService userService) {
        this.userService = userService;
    }

    @FXML
    public DialogPane formDialogPane;
    @FXML
    public TextField userField;
    @FXML
    public PasswordField passwordField;
    @FXML
    public TextField visiblePasswordField;
    @FXML
    public PasswordField confirmPasswordField;
    @FXML
    public TextField visibleConfirmPasswordField;
    @FXML
    public ComboBox<UserRole> roleSelection;
    @FXML
    public Label info;

    @FXML
    public Button add;
    @FXML
    public Button close;
    private double dragOffsetX;
    private double dragOffsetY;

    @FXML
    private void initialize() {
        roleSelection.getItems().setAll(UserRole.values());
        visiblePasswordField.textProperty().bindBidirectional(passwordField.textProperty());
        visibleConfirmPasswordField.textProperty().bindBidirectional(confirmPasswordField.textProperty());
    }

    @FXML
    private void onClickAddUser() {
        info.setText("");
        validation.clear();
        String username = userField.getText().strip();
        validation.check(userField, username.matches("[a-zA-Z0-9._-]{3,64}"),
                "Use de 3 a 64 caracteres: letras, números, ponto, hífen ou sublinhado.");
        validation.check(roleSelection, roleSelection.getValue() != null, "Selecione uma função.");
        String password = passwordField.getText();
        String confirmation = confirmPasswordField.getText();
        validation.check(passwordField, !password.isBlank() && password.length() >= 8,
                "Informe uma senha com pelo menos 8 caracteres.");
        validation.check(passwordField, password.getBytes(StandardCharsets.UTF_8).length <= 72,
                "A senha deve ter no máximo 72 bytes em UTF-8.");
        validation.check(confirmPasswordField, !confirmation.isEmpty() && password.equals(confirmation),
                confirmation.isEmpty() ? "Confirme a senha." : "As duas senhas devem ser iguais.", passwordField);
        if (validation.hasErrors()) {
            validation.resize(formDialogPane);
            return;
        }
        formDialogPane.getContent().setDisable(true);
        userService.addUser(username, password, roleSelection.getValue())
                .whenComplete((response, failure) -> Platform.runLater(() -> {
                    formDialogPane.getContent().setDisable(false);
                    if (failure != null) {
                        showError(failure);
                        return;
                    }
                    close.getScene().getWindow().hide();
                    if (onAdded != null) {
                        onAdded.run();
                    }
                }));
    }

    public void onTogglePassword() {
        if (passwordVisibility) {
            visiblePasswordField.setVisible(false);
            visiblePasswordField.setManaged(false);
            visibleConfirmPasswordField.setVisible(false);
            visibleConfirmPasswordField.setManaged(false);
            passwordField.setVisible(true);
            passwordField.setManaged(true);
            confirmPasswordField.setVisible(true);
            confirmPasswordField.setManaged(true);
            passwordVisibility = false;
        } else {
            passwordField.setVisible(false);
            passwordField.setManaged(false);
            confirmPasswordField.setVisible(false);
            confirmPasswordField.setManaged(false);
            visiblePasswordField.setVisible(true);
            visiblePasswordField.setManaged(true);
            visibleConfirmPasswordField.setVisible(true);
            visibleConfirmPasswordField.setManaged(true);
            passwordVisibility = true;
        }
    }

    public void setOnAdded(Runnable onAdded) {
        this.onAdded = onAdded;
    }

    private void showError(Throwable failure) {
        Throwable cause = failure;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof ApiException apiError && apiError.isDuplicateRecord()) {
            validation.check(userField, false, "Este nome de usuário já está em uso.");
            validation.resize(formDialogPane);
            return;
        }
        info.setText(cause.getMessage() == null ? "Não foi possível criar o usuário." : cause.getMessage());
        if (info.getScene() != null && info.getScene().getWindow() instanceof Stage stage) {
            stage.sizeToScene();
        }
    }

    @FXML
    private void onClickCancel() {
        close.getScene().getWindow().hide();
    }

    @FXML
    private void onDragPressed(MouseEvent event) {
        Window window = formDialogPane.getScene().getWindow();
        dragOffsetX = event.getScreenX() - window.getX();
        dragOffsetY = event.getScreenY() - window.getY();
    }

    @FXML
    private void onDragMoved(MouseEvent event) {
        Window window = formDialogPane.getScene().getWindow();
        window.setX(event.getScreenX() - dragOffsetX);
        window.setY(event.getScreenY() - dragOffsetY);
    }
}
