package com.qualificamaisanaliticinterface.features.classes;

import com.qualificamaisanaliticinterface.utils.FormValidation;
import com.qualificamaisanaliticinterface.features.classes.dto.ClassDto;
import com.qualificamaisanaliticinterface.features.courses.dto.CourseDto;
import com.qualificamaisanaliticinterface.features.enuns.Period;
import com.qualificamaisanaliticinterface.features.enuns.StatusClass;
import com.qualificamaisanaliticinterface.features.registers.RegisterService;
import com.qualificamaisanaliticinterface.navigation.Navigator;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.controlsfx.control.SearchableComboBox;

import java.io.IOException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Collectors;

public class ClassBatchFormController {
    private final FormValidation validation = new FormValidation();

    private final RegisterService registerService;
    private final ClassService classService;

    public ClassBatchFormController() {
        this(new RegisterService(), new ClassService());
    }

    ClassBatchFormController(RegisterService registerService, ClassService classService) {
        this.registerService = registerService;
        this.classService = classService;
    }

    @FXML
    public DialogPane formDialogPane;
    @FXML
    public SearchableComboBox<CourseDto> courseField;
    @FXML
    public DatePicker startDateField;
    @FXML
    public DatePicker finishDateField;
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
    @FXML
    public RadioButton sunday;
    @FXML
    public RadioButton monday;
    @FXML
    public RadioButton tuesday;
    @FXML
    public RadioButton wednesday;
    @FXML
    public RadioButton thursday;
    @FXML
    public RadioButton friday;
    @FXML
    public RadioButton saturday;

    @FXML
    private VBox fields;
    @FXML
    private HBox weekdayInput;
    @FXML
    private VBox preview;
    @FXML
    private Label previewSummary;
    @FXML
    private ListView<BatchDay> previewDays;
    @FXML
    private Button edit;

    private CourseDto batchCourse;
    private Period batchPeriod;
    private boolean submitted;
    private boolean busy;

    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final PseudoClass NEEDS_ATTENTION = PseudoClass.getPseudoClass("needs-attention");

    private enum BatchStatus { READY, REGISTERED, CREATED, FAILED }

    private record BatchDay(ClassSchedule schedule, boolean overlap, BatchStatus status, String error) {
        BatchDay withStatus(BatchStatus status, String error) {
            return new BatchDay(schedule, overlap, status, error);
        }

        boolean pending() {
            return status == BatchStatus.READY || status == BatchStatus.FAILED;
        }
    }

    private Runnable onAdded;
    private double dragOffsetX;
    private double dragOffsetY;

    @FXML
    private void initialize() {
        FormValidation.configureDatePicker(startDateField);
        FormValidation.configureDatePicker(finishDateField);
        startDateField.setValue(LocalDate.now());
        finishDateField.setValue(LocalDate.now().plusDays(1));
        preview.managedProperty().bind(preview.visibleProperty());
        fields.visibleProperty().bind(preview.visibleProperty().not());
        fields.managedProperty().bind(fields.visibleProperty());
        edit.managedProperty().bind(edit.visibleProperty());
        info.visibleProperty().bind(info.textProperty().isNotEmpty());
        info.managedProperty().bind(info.visibleProperty());
        previewDays.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(BatchDay day, boolean empty) {
                super.updateItem(day, empty);
                pseudoClassStateChanged(NEEDS_ATTENTION, !empty && day != null
                        && (day.status() == BatchStatus.FAILED || (day.status() == BatchStatus.READY && day.overlap())));
                if (empty || day == null) {
                    setText(null);
                    setTooltip(null);
                    return;
                }
                String detail = switch (day.status()) {
                    case READY -> day.overlap() ? "Horário sobreposto a outra aula" : "A cadastrar";
                    case REGISTERED -> "Já cadastrada";
                    case CREATED -> "Cadastrada";
                    case FAILED -> "Falha no cadastro";
                };
                setText(day.schedule().start().format(DISPLAY_DATE) + "   •   " + detail);
                setTooltip(day.error() == null ? null : new Tooltip(day.error()));
            }
        });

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
        registerService.findCourses().thenApply( courses -> {
            Platform.runLater(() -> {
                courseField.getItems().setAll(courses);
                courseField.setValue(selectedCourse == null ? null : courses.stream()
                        .filter(course -> course.id().equals(selectedCourse.id())).findFirst().orElse(null));
                add.setDisable(courses.isEmpty());
                info.setText(courses.isEmpty() ? "Cadastre um curso antes de criar aulas." : "");
            });
            return null;
        }).exceptionally(failure -> {
            Platform.runLater(() -> showError(failure));
            return null;
        });
    }

    @FXML
    private void onClickAddClassInBatch() {
        if (busy) {
            return;
        }
        if (preview.isVisible()) {
            submitPreview();
            return;
        }
        buildPreview();
    }

    private void buildPreview() {
        info.setText("");
        validation.clear();
        CourseDto course = courseField.getValue();
        validation.check(courseField, course != null && course.id() != null, "Selecione um curso.");
        LocalDate startDate = validation.date(startDateField, "Informe o primeiro dia das aulas.");
        LocalDate finishDate = validation.date(finishDateField, "Informe o último dia das aulas.");
        validation.check(finishDateField, startDate == null || finishDate == null || finishDate.isAfter(startDate),
                "A data final deve ser posterior à data inicial.", startDateField);
        LocalTime start = validation.time(startField);
        LocalTime finish = validation.time(finishField);
        validation.check(finishField, start == null || finish == null || start.isBefore(finish),
                "O início da aula deve ser anterior ao final.", startField);

        Map<DayOfWeek, RadioButton> weekdays = Map.of(DayOfWeek.SUNDAY, sunday, DayOfWeek.MONDAY, monday,
                DayOfWeek.TUESDAY, tuesday, DayOfWeek.WEDNESDAY, wednesday, DayOfWeek.THURSDAY, thursday,
                DayOfWeek.FRIDAY, friday, DayOfWeek.SATURDAY, saturday);
        Node[] weekdayInputs = {sunday, monday, tuesday, wednesday, thursday, friday, saturday,
                startDateField, finishDateField};
        validation.check(weekdayInput, weekdays.values().stream().anyMatch(RadioButton::isSelected),
                "Selecione pelo menos um dia da semana.", weekdayInputs);
        if (validation.hasErrors()) {
            validation.resize(formDialogPane);
            return;
        }
        var schedules = startDate.datesUntil(finishDate.plusDays(1))
                .filter(date -> weekdays.get(date.getDayOfWeek()).isSelected())
                .map(date -> ClassSchedule.of(date, start, finish)).toList();
        if (schedules.isEmpty()) {
            validation.check(weekdayInput, false, "Nenhum dos dias selecionados ocorre no período.", weekdayInputs);
            validation.resize(formDialogPane);
            return;
        }

        setBusy(true, "Consultando os horários cadastrados...");
        classService.findAll().whenComplete((lessons, failure) -> Platform.runLater(() -> {
            setBusy(false, "");
            if (failure != null) {
                showError(failure);
                return;
            }
            var scheduled = scheduledLessons(lessons);
            var existingTimes = scheduled.stream().map(ClassSchedule::of)
                    .filter(Objects::nonNull).toList();
            var courseTimes = scheduled.stream().filter(lesson -> lesson.course() != null
                            && course.id().equals(lesson.course().id()))
                    .map(ClassSchedule::of).filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            var days = schedules.stream().map(schedule -> new BatchDay(schedule,
                    existingTimes.stream().anyMatch(schedule::overlaps),
                    courseTimes.contains(schedule) ? BatchStatus.REGISTERED : BatchStatus.READY, null)).toList();
            batchCourse = course;
            batchPeriod = start.isBefore(LocalTime.NOON) ? Period.MORNING
                    : start.isBefore(LocalTime.of(18, 0)) ? Period.AFTERNOON : Period.NIGHT;
            previewSummary.setText(course.name() + "   •   " + start + " – " + finish + "   •   " + days.size() + " data(s)");
            previewDays.getItems().setAll(days);
            preview.setVisible(true);
            edit.setVisible(true);
            add.setText("Confirmar cadastro");
            add.setDisable(days.stream().noneMatch(BatchDay::pending));
        }));
    }

    private void submitPreview() {
        setBusy(true, "Cadastrando as aulas...");
        List<BatchDay> current = List.copyOf(previewDays.getItems());
        CompletableFuture<List<ClassDto>> existing = submitted
                ? classService.findAll().thenApply(this::scheduledLessons)
                : CompletableFuture.completedFuture(List.of());
        submitted = true;
        edit.setVisible(false);
        existing.thenCompose(lessons -> {
            CompletableFuture<List<BatchDay>> result = CompletableFuture.completedFuture(new ArrayList<>());
            for (BatchDay day : current) {
                result = result.thenCompose(days -> submitDay(day, lessons).thenApply(updated -> {
                    days.add(updated);
                    return days;
                }));
            }
            return result;
        }).whenComplete((days, failure) -> Platform.runLater(() -> {
            setBusy(false, "");
            if (failure != null) {
                add.setText("Tentar falhas novamente");
                showError(failure);
                return;
            }
            finishSubmission(current, days);
        }));
    }

    private CompletableFuture<BatchDay> submitDay(BatchDay day, List<ClassDto> existing) {
        if (!day.pending()) {
            return CompletableFuture.completedFuture(day);
        }
        if (existing.stream().anyMatch(lesson -> day.schedule().matches(lesson, batchCourse.id()))) {
            return CompletableFuture.completedFuture(day.withStatus(BatchStatus.REGISTERED, null));
        }
        return CompletableFuture.completedFuture(day).thenCompose(ignored ->
                classService.addClass(day.schedule().start().toLocalDate().toString(), batchPeriod,
                        day.schedule().start().toLocalTime().toString(), day.schedule().end().toLocalTime().toString(),
                        StatusClass.ACTIVE, batchCourse.id()))
                .handle((response, failure) -> failure == null
                        ? day.withStatus(BatchStatus.CREATED, null)
                        : day.withStatus(BatchStatus.FAILED, errorMessage(failure)));
    }

    private void finishSubmission(List<BatchDay> before, List<BatchDay> days) {
        previewDays.getItems().setAll(days);
        if (onAdded != null && days.stream().filter(BatchDay::pending).count()
                < before.stream().filter(BatchDay::pending).count()) {
            onAdded.run();
        }
        var failed = days.stream().filter(BatchDay::pending).toList();
        if (failed.isEmpty()) {
            close.getScene().getWindow().hide();
            return;
        }
        add.setText("Tentar falhas novamente");
        info.setText(failed.size() + " data(s) com falha. " + failed.getFirst().error());
    }

    private List<ClassDto> scheduledLessons(List<ClassDto> lessons) {
        return lessons.stream().filter(lesson -> lesson.statusClass() != StatusClass.CANCELED).toList();
    }

    @FXML
    private void onEditPreview() {
        preview.setVisible(false);
        edit.setVisible(false);
        add.setText("Ver prévia");
        add.setDisable(false);
        info.setText("");
    }

    private void setBusy(boolean busy, String message) {
        this.busy = busy;
        fields.setDisable(busy);
        add.setDisable(busy);
        edit.setDisable(busy);
        close.setDisable(busy);
        if (formDialogPane.getHeader() != null
                && formDialogPane.getHeader().lookup(".window-close") instanceof Button windowClose) {
            windowClose.setDisable(busy);
        }
        info.setText(message);
    }

    public void onClickAddClassPage(ActionEvent actionEvent) {
        Stage currentWindow = (Stage) formDialogPane.getScene().getWindow();
        Scene ownerScene = currentWindow.getOwner().getScene();
        currentWindow.close();
        Platform.runLater(() -> {
            try {
                Navigator.openForm(ownerScene, "/views/pages/classes/class-form.fxml",
                        (ClassFormController controller) -> controller.setOnAdded(onAdded));
            } catch (IOException e) {
                throw new CompletionException("Não foi possível carregar a pagina de aulas!", e);
            }
        });
    }

    @FXML
    private void onClickCancel() {
        close.getScene().getWindow().hide();
    }

    private void showError(Throwable failure) {
        info.setText(errorMessage(failure));
        if (info.getScene() != null && info.getScene().getWindow() instanceof Stage stage) {
            stage.sizeToScene();
        }
    }

    private String errorMessage(Throwable failure) {
        Throwable cause = failure;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.getMessage() == null ? "Não foi possível concluir a operação." : cause.getMessage();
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
