package com.qualificamaisanaliticinterface.features.courses;

import com.qualificamaisanaliticinterface.utils.FormValidation;
import com.qualificamaisanaliticinterface.features.enuns.Period;
import com.qualificamaisanaliticinterface.features.enuns.StatusCourse;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.time.LocalDate;
import java.util.concurrent.CompletionException;

public class CoursesFormController {
    private final FormValidation validation = new FormValidation();

    private final CourseService courseService = new CourseService();

    @FXML
    public DialogPane formDialogPane;
    @FXML
    public Button close;
    @FXML
    public Button add;
    @FXML
    public Label info;
    @FXML
    public TextField nameField;
    @FXML
    public TextField descriptionField;
    @FXML
    public ComboBox<Period> periodField;
    @FXML
    public DatePicker startField;
    @FXML
    public DatePicker finishField;
    @FXML
    public TextField maxStudents;

    private Runnable onAdded;
    private double dragOffsetX;
    private double dragOffsetY;

    @FXML
    private void initialize() {
        FormValidation.configureDatePicker(startField);
        FormValidation.configureDatePicker(finishField);
        startField.setValue(LocalDate.now());
        finishField.setValue(LocalDate.now().plusDays(1));
        periodField.getItems().setAll(Period.values());
    }

    @FXML
    private void onClickAddCourse() {
        info.setText("");
        validation.clear();
        String name = nameField.getText();
        validation.check(nameField, !name.isBlank() && name.length() <= 255,
                "Informe o nome do curso com até 255 caracteres.");
        String description = descriptionField.getText();
        validation.check(descriptionField, !description.isBlank() && description.length() <= 255,
                "Informe a descrição do curso com até 255 caracteres.");
        validation.check(periodField, periodField.getValue() != null, "Selecione o período do curso.");
        Integer capacity = validation.integer(maxStudents, 1, "Informe um número inteiro de vagas maior que zero.");
        LocalDate startDate = validation.date(startField, "Informe a data inicial do curso.");
        LocalDate finishDate = validation.date(finishField, "Informe a data final do curso.");
        validation.check(finishField, startDate == null || finishDate == null || !finishDate.isBefore(startDate),
                "A data final deve ser igual ou posterior à data inicial.", startField);
        if (validation.hasErrors()) {
            validation.resize(formDialogPane);
            return;
        }
        formDialogPane.getContent().setDisable(true);
        courseService.addCourse(name, description, startDate.toString(), finishDate.toString(),
                StatusCourse.ACTIVE, periodField.getValue(), capacity)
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

    @FXML
    private void onClickCancel() {
        close.getScene().getWindow().hide();
    }

    private void showError(Throwable failure) {
        Throwable cause = failure;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        info.setText(cause.getMessage() == null ? "Não foi possível criar a inscrição." : cause.getMessage());
        if (info.getScene() != null && info.getScene().getWindow() instanceof Stage stage) {
            stage.sizeToScene();
        }
    }

    public void setOnAdded(Runnable onAdded) {
        this.onAdded = onAdded;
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
