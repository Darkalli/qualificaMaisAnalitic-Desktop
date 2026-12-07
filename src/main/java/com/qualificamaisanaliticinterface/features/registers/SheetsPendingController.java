package com.qualificamaisanaliticinterface.features.registers;

import com.qualificamaisanaliticinterface.features.registers.dto.SheetsPendingDto.FieldError;
import com.qualificamaisanaliticinterface.features.registers.dto.SheetsPendingDto.ImportResult;
import com.qualificamaisanaliticinterface.features.registers.dto.SheetsPendingDto.Summary;
import com.qualificamaisanaliticinterface.navigation.Navigator;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.fxml.FXML;
import javafx.scene.control.*;

import java.io.IOException;
import java.util.stream.Collectors;

import static com.qualificamaisanaliticinterface.features.registers.SheetsPendingService.message;
import static com.qualificamaisanaliticinterface.features.registers.SheetsPendingService.status;

public class SheetsPendingController {
    private final SheetsPendingService service = new SheetsPendingService();
    private final BooleanProperty busy = new SimpleBooleanProperty();
    private Runnable onImported;
    private int refreshGeneration;

    @FXML private TableView<Summary> pendingTable;
    @FXML private TableColumn<Summary, String> statusColumn;
    @FXML private TableColumn<Summary, String> nameColumn;
    @FXML private TableColumn<Summary, String> courseColumn;
    @FXML private TableColumn<Summary, String> rowColumn;
    @FXML private TableColumn<Summary, String> errorsColumn;
    @FXML private Button refreshButton;
    @FXML private Button editButton;
    @FXML private Button deleteButton;
    @FXML private Label feedback;

    @FXML
    private void initialize() {
        statusColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper("Com erro"));
        statusColumn.setCellFactory(column -> wrappingCell(column, true));
        nameColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().fullName()));
        nameColumn.setCellFactory(column -> wrappingCell(column, false));
        courseColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().courseName()));
        courseColumn.setCellFactory(column -> wrappingCell(column, false));
        rowColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(String.valueOf(cell.getValue().row())));
        errorsColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().errors().stream()
                .map(FieldError::message).collect(Collectors.joining("\n"))));
        errorsColumn.setCellFactory(column -> wrappingCell(column, false));

        var noSelection = Bindings.isNull(pendingTable.getSelectionModel().selectedItemProperty());
        editButton.disableProperty().bind(busy.or(noSelection));
        deleteButton.disableProperty().bind(busy.or(noSelection));
        refreshButton.disableProperty().bind(busy);
        feedback.managedProperty().bind(feedback.textProperty().isNotEmpty());
        pendingTable.setRowFactory(table -> {
            TableRow<Summary> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty() && !editButton.isDisabled()) {
                    onEditClick();
                }
            });
            return row;
        });
        refresh();
    }

    private TableCell<Summary, String> wrappingCell(TableColumn<Summary, String> column, boolean error) {
        return new TableCell<>() {
            private final Label label = new Label();
            {
                label.setWrapText(true);
                label.prefWidthProperty().bind(column.widthProperty().subtract(20));
                if (error) label.getStyleClass().add("field-error");
            }

            @Override
            protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                label.setText(value == null || value.isBlank() ? "—" : value);
                setGraphic(empty ? null : label);
            }
        };
    }

    @FXML
    private void onRefreshClick() {
        showFeedback("", false);
        refresh();
    }

    private void refresh() {
        int generation = ++refreshGeneration;
        busy.set(true);
        pendingTable.setPlaceholder(new Label("Carregando pendências..."));
        service.findAll().whenComplete((items, failure) -> Platform.runLater(() -> {
            if (generation != refreshGeneration) return;
            busy.set(false);
            if (failure != null) {
                pendingTable.getItems().clear();
                pendingTable.setPlaceholder(new Label(message(failure, "Não foi possível carregar as pendências.")));
                return;
            }
            pendingTable.getItems().setAll(items);
            pendingTable.setPlaceholder(new Label("Nenhuma inscrição do Sheets com erro."));
        }));
    }

    @FXML
    private void onEditClick() {
        Summary selected = pendingTable.getSelectionModel().getSelectedItem();
        if (selected == null || busy.get()) return;
        showFeedback("", false);
        try {
            Navigator.openForm(pendingTable.getScene(), "/views/pages/registers/sheets-pending-edit.fxml",
                    (SheetsPendingEditController controller) -> controller.open(service, selected.id(),
                            this::refresh, result -> showImported(selected.id(), result)));
        } catch (IOException failure) {
            showFeedback("Não foi possível abrir a edição da pendência.", true);
        }
    }

    @FXML
    private void onDeleteClick() {
        Summary selected = pendingTable.getSelectionModel().getSelectedItem();
        if (selected == null || busy.get()) return;
        ButtonType confirm = new ButtonType("Excluir pendência", ButtonBar.ButtonData.OK_DONE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                "A linha %d será descartada da lista de pendências. A resposta original será preservada no Sheets."
                        .formatted(selected.row()), ButtonType.CANCEL, confirm);
        alert.initOwner(pendingTable.getScene().getWindow());
        alert.setTitle("Excluir pendência");
        alert.setHeaderText("Excluir esta pendência de inscrição?");
        if (alert.showAndWait().orElse(ButtonType.CANCEL) != confirm) return;

        busy.set(true);
        showFeedback("", false);
        service.delete(selected.id()).whenComplete((unused, failure) -> Platform.runLater(() -> {
            busy.set(false);
            if (failure == null) {
                remove(selected.id());
                showFeedback("Pendência excluída.", false);
            } else {
                showFeedback(message(failure, "Não foi possível excluir a pendência."), true);
                if (status(failure) == 404) refresh();
            }
        }));
    }

    private void showImported(long id, ImportResult result) {
        remove(id);
        if (busy.get()) refresh();
        String summary = result.inserted() > 0 ? "Inscrição importada." : "A inscrição já estava cadastrada.";
        if (!result.conflicts().isEmpty()) {
            summary += " A API registrou divergências e preservou os dados cadastrados.";
        }
        showFeedback(summary, false);
        onImported.run();
    }

    private void remove(long id) {
        pendingTable.getItems().removeIf(item -> item.id() == id);
    }

    private void showFeedback(String text, boolean error) {
        feedback.getStyleClass().removeAll("field-error");
        if (error) feedback.getStyleClass().add("field-error");
        feedback.setText(text);
    }

    @FXML
    private void onCloseClick() {
        pendingTable.getScene().getWindow().hide();
    }

    void setOnImported(Runnable onImported) {
        this.onImported = onImported;
    }
}
