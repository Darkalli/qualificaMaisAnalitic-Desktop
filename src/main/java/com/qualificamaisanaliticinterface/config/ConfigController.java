package com.qualificamaisanaliticinterface.config;

import com.qualificamaisanaliticinterface.utils.FormValidation;
import com.google.gson.Gson;
import com.qualificamaisanaliticinterface.api.ApiClient;
import com.qualificamaisanaliticinterface.api.ApiException;
import com.qualificamaisanaliticinterface.config.dto.SheetsSettings;
import com.qualificamaisanaliticinterface.session.UserSession;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.concurrent.CompletionException;

public class ConfigController {
    private final FormValidation validation = new FormValidation();
    private final FormValidation sheetsValidation = new FormValidation();
    private static final String SHEETS_SETTINGS_PATH = "/api/sheets/settings";

    @FXML
    private DialogPane configPane;
    @FXML
    private TextField apiUrlField;
    @FXML
    private TextField supersetUrlField;
    @FXML
    private Label configError;
    @FXML
    private Button saveButton;
    @FXML
    private Button checkUpdatesButton;
    @FXML
    private Label updateStatus;
    @FXML
    private Hyperlink downloadUpdateLink;
    @FXML
    private VBox sheetsSection;
    @FXML
    private CheckBox sheetsEnabled;
    @FXML
    private TextField spreadsheetIdField;
    @FXML
    private Button saveSheetsButton;
    @FXML
    private Label sheetsStatus;

    private final ConnectionVerifier verifier;
    private final UpdateService updateService = new UpdateService();
    private final Gson gson = new Gson();
    private ApiClient sheetsApi;

    public ConfigController() {
        this(new ConnectionVerifier());
    }

    ConfigController(ConnectionVerifier verifier) {
        this.verifier = verifier;
    }

    @FXML
    private void initialize() {
        AppConfig.ConnectionAddresses addresses = AppConfig.configuredAddresses();
        apiUrlField.setPromptText(addresses.api());
        supersetUrlField.setPromptText(addresses.superset());

        var session = UserSession.current();
        if (session != null && session.user() != null && "ADMIN".equals(session.user().role())) {
            sheetsSection.setManaged(true);
            sheetsSection.setVisible(true);
            sheetsApi = new ApiClient();
            loadSheetsSettings();
        }
    }

    private void loadSheetsSettings() {
        setSheetsEditingDisabled(true);
        showSheetsFeedback("Carregando configuração da coleta...", false);
        sheetsApi.get(SHEETS_SETTINGS_PATH)
                .thenApply(json -> gson.fromJson(json, SheetsSettings.class))
                .whenComplete((settings, failure) -> Platform.runLater(() -> {
                    if (failure != null || settings == null || settings.spreadsheetId() == null) {
                        showSheetsFailure(failure, "Não foi possível carregar a configuração da coleta.");
                        return;
                    }
                    sheetsEnabled.setSelected(settings.enabled());
                    spreadsheetIdField.setText(settings.spreadsheetId());
                    sheetsStatus.setManaged(false);
                    sheetsStatus.setVisible(false);
                    setSheetsEditingDisabled(false);
                }));
    }

    @FXML
    private void onSaveSheetsClick() {
        sheetsValidation.clear();
        String spreadsheetId = spreadsheetIdField.getText().strip();
        boolean enabled = sheetsEnabled.isSelected();
        if ((enabled || !spreadsheetId.isEmpty()) && !spreadsheetId.matches("[A-Za-z0-9_-]{1,255}")) {
            sheetsStatus.setVisible(false);
            sheetsStatus.setManaged(false);
            sheetsValidation.check(spreadsheetIdField, false, "Informe um ID de planilha válido.", sheetsEnabled);
            sheetsValidation.resize(configPane);
            return;
        }

        setSheetsEditingDisabled(true);
        showSheetsFeedback("Salvando configuração da coleta...", false);
        String json = gson.toJson(new SheetsSettings(enabled, spreadsheetId));
        sheetsApi.put(SHEETS_SETTINGS_PATH, json).whenComplete((response, failure) -> Platform.runLater(() -> {
            setSheetsEditingDisabled(false);
            if (failure != null) {
                showSheetsFailure(failure, "Não foi possível salvar a configuração da coleta.");
                return;
            }
            spreadsheetIdField.setText(spreadsheetId);
            showSheetsFeedback(enabled ? "Coleta automática ativada." : "Coleta automática desativada.", false);
        }));
    }

    private void setSheetsEditingDisabled(boolean disabled) {
        sheetsEnabled.setDisable(disabled);
        spreadsheetIdField.setDisable(disabled);
        saveSheetsButton.setDisable(disabled);
    }

    private void showSheetsFailure(Throwable failure, String fallback) {
        Throwable cause = failure instanceof CompletionException ? failure.getCause() : failure;
        if (cause instanceof ApiException apiError) {
            String message = apiError.getStatusCode() == 404
                    ? "Atualize a API para configurar a coleta pelo aplicativo."
                    : apiError.getMessage();
            showSheetsFeedback(message, true);
            return;
        }
        showSheetsFeedback(fallback, true);
    }

    private void showSheetsFeedback(String message, boolean error) {
        Stage stage = configPane.getScene() == null ? null : (Stage) configPane.getScene().getWindow();
        showFeedback(sheetsStatus, message, error, stage);
    }

    @FXML
    private void onCheckUpdatesClick() {
        Stage stage = (Stage) configPane.getScene().getWindow();
        downloadUpdateLink.setVisible(false);
        downloadUpdateLink.setManaged(false);
        downloadUpdateLink.setOnAction(null);
        String version = AppVersion.current().orElse("");
        if (version.isEmpty()) {
            showFeedback(updateStatus, "Não foi possível identificar a versão instalada.", true, stage);
            return;
        }

        checkUpdatesButton.setDisable(true);
        showFeedback(updateStatus, "Verificando atualizações...", false, stage);
        updateService.check(version).whenComplete((available, failure) -> Platform.runLater(() -> {
            if (!stage.isShowing()) {
                return;
            }
            checkUpdatesButton.setDisable(false);
            if (failure != null) {
                showUpdateFailure(failure, stage);
                return;
            }
            available.ifPresent(release -> {
                downloadUpdateLink.setVisited(false);
                downloadUpdateLink.setOnAction(event -> openInstaller(release.installer(), stage));
                downloadUpdateLink.setManaged(true);
                downloadUpdateLink.setVisible(true);
            });
            String message = available.map(release -> "Versão " + release.tag() + " disponível. Versão instalada: " + version)
                    .orElse("Nenhuma atualização disponível para a versão " + version + ".");
            showFeedback(updateStatus, message, false, stage);
        }));
    }

    private void openInstaller(URI installer, Stage stage) {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            try {
                Desktop.getDesktop().browse(installer);
                return;
            } catch (IOException exception) {
                System.getLogger(ConfigController.class.getName()).log(System.Logger.Level.WARNING,
                        "Não foi possível abrir o link do instalador.", exception);
            }
        }
        showFeedback(updateStatus, "Não foi possível abrir o navegador para baixar o instalador.", true, stage);
    }

    private void showUpdateFailure(Throwable failure, Stage stage) {
        Throwable cause = failure instanceof CompletionException && failure.getCause() != null
                ? failure.getCause() : failure;
        var logger = System.getLogger(ConfigController.class.getName());
        if (cause instanceof UpdateService.ReleaseCheckException) {
            logger.log(System.Logger.Level.WARNING, cause.getMessage());
            showFeedback(updateStatus, cause.getMessage(), true, stage);
            return;
        }
        logger.log(System.Logger.Level.WARNING, "Não foi possível verificar atualizações.", cause);
        showFeedback(updateStatus, "Não foi possível verificar atualizações. Tente novamente.", true, stage);
    }

    @FXML
    private void onSaveClick() {
        Stage stage = (Stage) configPane.getScene().getWindow();
        String apiInput = apiUrlField.getText();
        String supersetInput = supersetUrlField.getText();
        if (apiInput.isBlank() && supersetInput.isBlank()) {
            stage.hide();
            return;
        }

        configError.setVisible(false);
        configError.setManaged(false);
        validation.clear();
        var current = AppConfig.configuredAddresses();
        String api = connectionInput(apiUrlField, current.api(), "da API", true);
        String superset = connectionInput(supersetUrlField, current.superset(), "do Superset", false);
        if (validation.hasErrors()) {
            validation.resize(configPane);
            return;
        }
        var changes = new AppConfig.ConnectionAddresses(api, superset);

        setChecking(true);
        showFeedback("Testando conexão…", false, stage);
        verifier.verify(changes).whenComplete((errors, failure) -> Platform.runLater(() -> {
            if (!stage.isShowing()) {
                return;
            }
            setChecking(false);
            if (failure != null) {
                showFeedback("Não foi possível concluir o teste de conexão. Tente novamente.", true, stage);
                return;
            }
            if (!errors.isEmpty()) {
                configError.setVisible(false);
                configError.setManaged(false);
                for (String error : errors) {
                    TextField field = error.startsWith("API:") ? apiUrlField : supersetUrlField;
                    validation.check(field, false, error);
                }
                validation.resize(configPane);
                return;
            }
            try {
                AppConfig.saveConnections(changes);
                stage.hide();
            } catch (IOException | IllegalArgumentException exception) {
                showFeedback("Não foi possível salvar os endereços. Tente novamente.", true, stage);
            }
        }));
    }

    private String connectionInput(TextField field, String current, String label, boolean api) {
        try {
            return AppConfig.normalizeInput(field.getText(), current, label, api);
        } catch (IllegalArgumentException invalidUrl) {
            validation.check(field, false, invalidUrl.getMessage());
            return "";
        }
    }

    private void setChecking(boolean checking) {
        saveButton.setDisable(checking);
        apiUrlField.setDisable(checking);
        supersetUrlField.setDisable(checking);
    }

    private void showFeedback(String message, boolean error, Stage stage) {
        showFeedback(configError, message, error, stage);
    }

    private void showFeedback(Label label, String message, boolean error, Stage stage) {
        label.setText(message);
        label.getStyleClass().removeAll("config-description", "config-error");
        label.getStyleClass().add(error ? "config-error" : "config-description");
        label.setManaged(true);
        label.setVisible(true);
        if (stage != null) {
            stage.sizeToScene();
        }
    }
}
