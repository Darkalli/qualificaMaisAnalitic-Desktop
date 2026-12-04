package com.qualificamaisanaliticinterface.features.classes;

import com.qualificamaisanaliticinterface.api.ApiException;
import com.qualificamaisanaliticinterface.utils.FormValidation;
import com.qualificamaisanaliticinterface.features.classes.dto.ClassDto;
import com.qualificamaisanaliticinterface.features.courses.CourseService;
import com.qualificamaisanaliticinterface.features.courses.dto.CourseDto;
import com.qualificamaisanaliticinterface.features.enuns.Period;
import com.qualificamaisanaliticinterface.features.registers.RegisterService;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.controlsfx.control.SearchableComboBox;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Objects;
import java.util.concurrent.CompletionException;

public class ClassUpdateController {
    private final FormValidation validation = new FormValidation();

    private final CourseService courseService;
    private final ClassService classService;

    public ClassUpdateController() {
        this(new CourseService(), new ClassService());
    }

    ClassUpdateController(CourseService courseService, ClassService classService) {
        this.courseService = courseService;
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
    private ClassDto courseClass;
    private Runnable onChanged;
    private double dragOffsetX;
    private double dragOffsetY;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);
    private boolean loading = true;
    private boolean saving;

    @FXML
    private void initialize() {
        add.setDisable(true);
        FormValidation.configureDatePicker(dateField);
        configureTime(startField);
        configureTime(finishField);
        courseField.setOnShown(event -> {
            if (courseField.lookup(".combo-box-search") instanceof TextField search) {
                search.setPromptText("Pesquisar curso...");
            }
        });
        info.setText("Carregando cursos...");
        courseService.findAll().whenComplete((courses, failure) -> Platform.runLater(() -> {
            loading = false;
            if (failure != null) {
                showError(failure);
            } else {
                CourseDto selected = courseField.getValue();
                courseField.getItems().setAll(courses);
                if (courseClass != null) retainCourse(courseClass.course());
                retainCourse(selected);
                courseField.setValue(selected);
                info.setText("");
            }
            updateSaveState();
        }));
    }

    private void configureTime(TextField field) {
        field.setTextFormatter(new TextFormatter<String>(change -> {
            String text = change.getControlNewText();
            if (!text.matches("[0-9]{0,2}(:[0-9]{0,2})?")) return null;
            if (change.isAdded() && text.matches("[0-9]{2}")) {
                change.setRange(0, change.getControlText().length());
                change.setText(text + ":");
                change.selectRange(3, 3);
            }
            return change;
        }));
    }

    private void retainCourse(CourseDto course) {
        if (course != null && courseField.getItems().stream()
                .noneMatch(item -> Objects.equals(item.id(), course.id()))) {
            courseField.getItems().add(course);
        }
    }

    private void updateSaveState() {
        add.setDisable(courseClass == null || courseClass.id() == null || loading || saving);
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
        info.setText(cause.getMessage() == null ? "Não foi possível atualizar a aula." : cause.getMessage());
        if (info.getScene() != null && info.getScene().getWindow() instanceof Stage stage) {
            stage.sizeToScene();
        }
    }

    public void setClass(ClassDto courseClass) {
        this.courseClass = courseClass;
        retainCourse(courseClass.course());
        courseField.setValue(courseClass.course());
        dateField.setValue(LocalDate.parse(courseClass.day()));
        startField.setText(LocalTime.parse(courseClass.start()).format(TIME));
        finishField.setText(LocalTime.parse(courseClass.finish()).format(TIME));
        updateSaveState();
    }
    public void setOnChanged(Runnable onChanged) { this.onChanged = onChanged; }

    @FXML
    private void onClickChangeClass() {
        if (courseClass == null || courseClass.id() == null || loading || saving) return;
        info.setText("");
        validation.clear();
        CourseDto course = courseField.getValue();
        validation.check(courseField, course != null && course.id() != null, "Selecione um curso.");
        LocalDate day = validation.date(dateField, "Informe o dia da aula.");
        LocalTime start = validation.time(startField);
        LocalTime finish = validation.time(finishField);
        if (start != null && finish != null) {
            start = preserveSeconds(start, courseClass.start());
            finish = preserveSeconds(finish, courseClass.finish());
            validation.check(finishField, start.isBefore(finish),
                    "O início da aula deve ser anterior ao final.", startField);
        }
        if (validation.hasErrors()) {
            validation.resize(formDialogPane);
            return;
        }
        Period session =
                start.isBefore(LocalTime.NOON) ? Period.MORNING
                : start.isBefore(LocalTime.of(18, 0)) ? Period.AFTERNOON
                : Period.NIGHT;
        saving = true;
        updateSaveState();
        formDialogPane.getContent().setDisable(true);
        classService.updateClass(courseClass.id(), day.toString(), session,
                start.toString(), finish.toString(), null, course.id())
                .whenComplete((response, failure) -> Platform.runLater(() -> {
                    saving = false;
                    formDialogPane.getContent().setDisable(false);
                    updateSaveState();
                    if (failure != null) {
                        showError(failure);
                        return;
                    }
                    close.getScene().getWindow().hide();
                    if (onChanged != null) onChanged.run();
                }));
    }

    private LocalTime preserveSeconds(LocalTime parsed, String original) {
        LocalTime previous = LocalTime.parse(original);
        return parsed.format(TIME).equals(previous.format(TIME)) ? previous : parsed;
    }

    @FXML
    private void onClickCancel() { close.getScene().getWindow().hide(); }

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

