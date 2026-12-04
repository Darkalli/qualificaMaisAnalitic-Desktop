package com.qualificamaisanaliticinterface.features.classes;

import com.qualificamaisanaliticinterface.api.ApiException;
import com.qualificamaisanaliticinterface.utils.FormValidation;
import com.qualificamaisanaliticinterface.features.courses.dto.CourseDto;
import com.qualificamaisanaliticinterface.features.enuns.Period;
import com.qualificamaisanaliticinterface.features.enuns.StatusClass;
import com.qualificamaisanaliticinterface.features.registers.RegisterService;
import com.qualificamaisanaliticinterface.navigation.Navigator;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.controlsfx.control.SearchableComboBox;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.concurrent.CompletionException;

public class ClassFormController {
    private final FormValidation validation = new FormValidation();

    private final RegisterService registerService;
    private final ClassService classService;

    public ClassFormController() {
        this(new RegisterService(), new ClassService());
    }

    ClassFormController(RegisterService registerService, ClassService classService) {
        this.registerService = registerService;
        this.classService = classService;
    }

    @FXML
    public DialogPane formDialogPane;
    @FXML
    public SearchableComboBox<CourseDto> courseField;
    @FXML
    public DatePicker dateField;
    @FXML
    public TextField startField;
    @FXML
    public TextField finishField;
    @FXML
    public Label info;
    @FXML
    public Button close;
    @FXML
    public Button add;


    private Runnable onAdded;
    private double dragOffsetX;
    private double dragOffsetY;

    @FXML
    private void initialize() {
        FormValidation.configureDatePicker(dateField);
        dateField.setValue(LocalDate.now());

        startField.setTextFormatter(new TextFormatter<String>(change -> {
            String text = change.getControlNewText();
            if (!text.matches("[0-9]{0,2}(:[0-9]{0,2})?")) {
                return null;
            }
            if (change.isAdded() && text.matches("[0-9]{2}")) {
                change.setRange(0, change.getControlText().length());
                change.setText(text + ":");
                change.selectRange(3, 3);
            }
            return change;
        }));
        finishField.setTextFormatter(new TextFormatter<String>(change -> {
            String text = change.getControlNewText();
            if (!text.matches("[0-9]{0,2}(:[0-9]{0,2})?")) {
                return null;
            }
            if (change.isAdded() && text.matches("[0-9]{2}")) {
                change.setRange(0, change.getControlText().length());
                change.setText(text + ":");
                change.selectRange(3, 3);
            }
            return change;
        }));

        courseField.setOnShown(event -> {
            if (courseField.lookup(".combo-box-search") instanceof TextField search) {
                search.setPromptText("Pesquisar curso...");
            }
        });
        loadOptions();
    }

    private void loadOptions() {
        add.setDisable(true);
        info.setText("Carregando cursos...");
        CourseDto selectedCourse = courseField.getValue();
        registerService.findCourses().thenApply(courses -> {
            Platform.runLater(() -> {
                courseField.getItems().setAll(courses);
                courseField.setValue(selectedCourse == null ? null : courses.stream()
                        .filter(course -> course.id().equals(selectedCourse.id())).findFirst().orElse(null));
                add.setDisable(courses.isEmpty());
                info.setText(courses.isEmpty() ? "Cadastre um curso antes de criar uma inscrição." : "");
            });
            return null;
        }).exceptionally(failure -> {
            Platform.runLater(() -> showError(failure));
            return null;
        });
    }

    @FXML
    private void onClickAddClass() {
        info.setText("");
        validation.clear();
        CourseDto course = courseField.getValue();
        validation.check(courseField, course != null && course.id() != null, "Selecione um curso.");
        LocalDate date = validation.date(dateField, "Informe o dia da aula.");
        LocalTime start = validation.time(startField);
        LocalTime finish = validation.time(finishField);
        validation.check(finishField, start == null || finish == null || start.isBefore(finish),
                "O início da aula deve ser anterior ao final.", startField);
        if (validation.hasErrors()) {
            validation.resize(formDialogPane);
            return;
        }
        Period period = start.isBefore(LocalTime.NOON) ? Period.MORNING
                : start.isBefore(LocalTime.of(18, 0)) ? Period.AFTERNOON : Period.NIGHT;

        formDialogPane.getContent().setDisable(true);
        classService.addClass(date.toString(), period, start.toString(), finish.toString(),
                StatusClass.ACTIVE, course.id()).whenComplete((response, failure) -> Platform.runLater(() -> {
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
    public void onClickAddClassInBatchPage(ActionEvent actionEvent) {
        Stage currentWindow = (Stage) formDialogPane.getScene().getWindow();
        Scene ownerScene = currentWindow.getOwner().getScene();
        currentWindow.close();
        Platform.runLater(() -> {
            try {
                Navigator.openForm(ownerScene, "/views/pages/classes/class-batch-form.fxml",
                        (ClassBatchFormController controller) -> controller.setOnAdded(onAdded));
            } catch (IOException e) {
                throw new CompletionException("Não foi possível carregar a pagina de aulas em lote!", e);
            }
        });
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
        if (cause instanceof ApiException apiError && apiError.getStatusCode() == 409
                && "O curso já possui uma aula registrada para este dia.".equals(apiError.getMessage())) {
            validation.check(dateField, false, apiError.getMessage(), courseField);
            validation.resize(formDialogPane);
            return;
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
