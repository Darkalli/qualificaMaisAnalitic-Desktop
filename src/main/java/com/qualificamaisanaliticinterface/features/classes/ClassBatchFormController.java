package com.qualificamaisanaliticinterface.features.classes;

import com.qualificamaisanaliticinterface.features.classes.dto.ClassDto;
import com.qualificamaisanaliticinterface.features.courses.dto.CourseDto;
import com.qualificamaisanaliticinterface.features.enuns.Period;
import com.qualificamaisanaliticinterface.features.enuns.StatusClass;
import com.qualificamaisanaliticinterface.features.registers.RegisterService;
import com.qualificamaisanaliticinterface.navigation.Navigator;
import com.qualificamaisanaliticinterface.utils.TextUtils;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.controlsfx.control.SearchableComboBox;

import java.io.IOException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Collectors;

public class ClassBatchFormController {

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
        TextUtils.configureDatePicker(startDateField);
        TextUtils.configureDatePicker(finishDateField);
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
        LocalDate startDate;
        LocalDate finishDate;
        CourseDto course = courseField.getValue();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT);


        if (course == null || course.id() == null) {
            showError(new IllegalArgumentException("Informe o curso"));
            return;
        }

        try {
            startDate = startDateField.getConverter().fromString(startDateField.getEditor().getText());
            finishDate = finishDateField.getConverter().fromString(finishDateField.getEditor().getText());
        } catch (RuntimeException invalidDate) {
            showError(new IllegalArgumentException("Informe uma data válida."));
            return;
        }

        if (startDate == null) {
            showError(new IllegalArgumentException("Informe o dia de começo das aulas."));
            return;
        } else if (finishDate == null) {
            showError(new IllegalArgumentException("Informe o dia de final das aulas."));
            return;
        } else if (!finishDate.isAfter(startDate)) {
            showError(new IllegalArgumentException("A data de começo deve ser anterior a de final."));
            return;
        }
        LocalTime start;
        LocalTime finish;

        try {
            start = LocalTime.parse(startField.getText(), formatter);
            finish = LocalTime.parse(finishField.getText(), formatter);
        } catch (RuntimeException invalidHour){
            showError(new IllegalArgumentException("Informe uma hora válida."));
            return;
        }
        if (start.equals(finish)) {
            info.setText("Informe horários diferentes para o início e o fim da aula.");
            return;
        }

        Map<DayOfWeek, RadioButton> weekdays = Map.of(DayOfWeek.SUNDAY, sunday, DayOfWeek.MONDAY, monday,
                DayOfWeek.TUESDAY, tuesday, DayOfWeek.WEDNESDAY, wednesday, DayOfWeek.THURSDAY, thursday,
                DayOfWeek.FRIDAY, friday, DayOfWeek.SATURDAY, saturday);
        if (weekdays.values().stream().noneMatch(RadioButton::isSelected)) {
            showError(new IllegalArgumentException("Selecione pelo menos um dia da semana."));
            return;
        }
        var schedules = startDate.datesUntil(finishDate.plusDays(1))
                .filter(date -> weekdays.get(date.getDayOfWeek()).isSelected())
                .map(date -> ClassSchedule.of(date, start, finish)).toList();
        if (schedules.isEmpty()) {
            info.setText("Nenhuma data corresponde aos dias da semana selecionados.");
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
