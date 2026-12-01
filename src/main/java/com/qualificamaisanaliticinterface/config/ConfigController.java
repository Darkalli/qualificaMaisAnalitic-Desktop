package com.qualificamaisanaliticinterface.config;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.concurrent.CompletionException;

public class ConfigController {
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

    private final ConnectionVerifier verifier;
    private final UpdateService updateService = new UpdateService();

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

        AppConfig.ConnectionAddresses changes;
        try {
            changes = AppConfig.resolveConnectionChanges(apiInput, supersetInput);
        } catch (IllegalArgumentException exception) {
            showFeedback(exception.getMessage(), true, stage);
            return;
        }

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
                showFeedback(String.join("\n", errors), true, stage);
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
        stage.sizeToScene();
    }
}
