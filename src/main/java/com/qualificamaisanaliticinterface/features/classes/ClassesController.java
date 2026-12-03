package com.qualificamaisanaliticinterface.features.classes;

import com.qualificamaisanaliticinterface.api.ApiException;
import com.qualificamaisanaliticinterface.features.classes.dto.ClassDto;
import com.qualificamaisanaliticinterface.features.classes.dto.PresenceDto;
import com.qualificamaisanaliticinterface.features.courses.dto.CourseDto;
import com.qualificamaisanaliticinterface.features.enuns.Period;
import com.qualificamaisanaliticinterface.features.enuns.PresenceStatus;
import com.qualificamaisanaliticinterface.features.enuns.StatusClass;
import com.qualificamaisanaliticinterface.features.registers.RegisterService;
import com.qualificamaisanaliticinterface.navigation.Navigator;
import com.qualificamaisanaliticinterface.utils.TextUtils;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import org.controlsfx.control.SearchableComboBox;

import java.io.IOException;
import java.text.DecimalFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static com.qualificamaisanaliticinterface.utils.TextUtils.configureEmptyText;
import static com.qualificamaisanaliticinterface.utils.TextUtils.formatDate;

public class ClassesController {

    private final ClassService classService;
    private final RegisterService registerService;


    public ClassesController() {
        this(new RegisterService(), new ClassService());
    }

    ClassesController(RegisterService registerService, ClassService classService) {
        this.registerService = registerService;
        this.classService = classService;
    }

    private List<ClassDto> allClasses = List.of();
    private boolean loaded;
    private long presenceRequestVersion = 0;
    private LocalDate weekStart = startOfWeek(LocalDate.now());

    private static final DateTimeFormatter WEEK_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DAY_HEADING =
            DateTimeFormatter.ofPattern("EEEE, dd/MM", Locale.forLanguageTag("pt-BR"));

    @FXML
    public Label presence;
    @FXML
    public TableView<ClassDto> classesTable;
    @FXML
    public TableColumn<ClassDto, String> courseColumn;
    @FXML
    public TableColumn<ClassDto, String> dateColumn;
    @FXML
    public TableColumn<ClassDto, String> startColumn;
    @FXML
    public TableColumn<ClassDto, String> finishColumn;
    @FXML
    public TableColumn<ClassDto, String> statusColumn;
    @FXML
    public TableColumn<ClassDto, Void> actionsColumn;
    @FXML
    public TableColumn<ClassDto, String> periodColumn;
    @FXML
    public SearchableComboBox<CourseDto> courseField;
    @FXML
    public ComboBox<Period> periodFilter;
    @FXML
    public DatePicker dateFilter;
    @FXML
    public Button search;
    @FXML
    public Hyperlink cleanFilter;
    @FXML
    private ToggleButton showCalendar;
    @FXML
    private VBox calendarPane;
    @FXML
    private GridPane weekGrid;
    @FXML
    private Label weekLabel;


    @FXML
    private void initialize() {
        TextUtils.configureCopy(classesTable);
        TextUtils.configureDatePicker(dateFilter);
        calendarPane.managedProperty().bind(calendarPane.visibleProperty());
        classesTable.visibleProperty().bind(calendarPane.visibleProperty().not());
        classesTable.managedProperty().bind(classesTable.visibleProperty());

        courseColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(cell.getValue().course() == null ? "Não informado" : cell.getValue().course().name()));
        dateColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(formatDate(cell.getValue().day())));
        periodColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(cell.getValue().session() == null ? "Não informado" : cell.getValue().session().toString()));
        startColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(formatDate(cell.getValue().start())));
        finishColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(formatDate(cell.getValue().finish())));
        statusColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(cell.getValue().statusClass() == null ? "Não informado" : cell.getValue().statusClass().toString()));
        actionsColumn.setCellFactory(column ->
                new ClassesActionsCell(this::loadClasses, this::applyFilters));
        periodFilter.getItems().setAll(Period.values());
        configureEmptyText(periodFilter, "Todos os períodos");

        courseField.setOnShown(event -> {
            if (courseField.lookup(".combo-box-search") instanceof TextField search) {
                search.setPromptText("Pesquisar curso...");
            }
        });

        loadClasses();
    }

    private void loadClasses() {
        classesTable.setPlaceholder(new Label("Carregando Aulas..."));
        classService.findAll().whenComplete((classes, failure) -> Platform.runLater(() -> {
            if (failure != null) {
                showLoadError(failure);
                return;
            }
            allClasses = classes;
            loaded = true;
            applyFilters();
        }));

        CourseDto selectedCourse = courseField.getValue();
        registerService.findCourses().thenApply(courses -> {
            Platform.runLater(() -> {
                courseField.getItems().setAll(courses);
                courseField.setValue(selectedCourse == null ? null : courses.stream()
                        .filter(course -> course.id().equals(selectedCourse.id())).findFirst().orElse(null));
            });
            return null;
        }).exceptionally(failure -> {
            Platform.runLater(() -> showLoadError(failure));
            return null;
        });
    }

    @FXML
    public void onNewClassClick() throws IOException {
        Navigator.openForm(classesTable.getScene(), "/views/pages/classes/class-batch-form.fxml",
                (ClassBatchFormController controller) -> controller.setOnAdded(this::loadClasses));
    }

    @FXML
    private void onSearchClick() {
        if (showCalendar.isSelected() && dateFilter.getValue() != null) {
            weekStart = startOfWeek(dateFilter.getValue());
        }
        applyFilters();
    }

    private void applyFilters() {
        if (!loaded) {
            if (showCalendar.isSelected()) {
                renderWeek(List.of());
            }
            return;
        }
        CourseDto course = courseField.getValue();
        Period selectedPeriod = periodFilter.getValue();
        LocalDate selectedDate = dateFilter.getValue();
        List<ClassDto> byCourseAndPeriod = allClasses.stream()
                .filter(courseClass -> selectedPeriod == null
                        || courseClass.session() == selectedPeriod)
                .filter(courseClass -> course == null
                        || (courseClass.course() != null && Objects.equals(courseClass.course().id(), course.id())))
                .toList();
        List<ClassDto> filtered = byCourseAndPeriod.stream()
                .filter(courseClass -> selectedDate == null
                        || selectedDate.equals(ClassSchedule.dateOf(courseClass)))
                .toList();

        classesTable.getItems().setAll(filtered);
        classesTable.setPlaceholder(new Label(
                allClasses.isEmpty()
                        ? "Nenhuma aula cadastrada."
                        : "Nenhuma aula encontrada para essa busca."
        ));
        if (!showCalendar.isSelected()) {
            updatePresenceAverage(filtered, Map.of());
            return;
        }
        var week = byCourseAndPeriod.stream().filter(lesson -> {
            LocalDate date = ClassSchedule.dateOf(lesson);
            return date != null && !date.isBefore(weekStart) && date.isBefore(weekStart.plusWeeks(1));
        }).sorted(Comparator.comparing(ClassDto::start, Comparator.nullsLast(Comparator.naturalOrder()))).toList();
        updatePresenceAverage(week, renderWeek(week));
    }

    @FXML
    private void onCalendarClick() {
        calendarPane.setVisible(showCalendar.isSelected());
        if (showCalendar.isSelected() && dateFilter.getValue() != null) {
            weekStart = startOfWeek(dateFilter.getValue());
        }
        applyFilters();
    }

    @FXML
    private void onPreviousWeek() {
        weekStart = weekStart.minusWeeks(1);
        applyFilters();
    }

    @FXML
    private void onNextWeek() {
        weekStart = weekStart.plusWeeks(1);
        applyFilters();
    }

    @FXML
    private void onCurrentWeek() {
        weekStart = startOfWeek(LocalDate.now());
        applyFilters();
    }

    private static LocalDate startOfWeek(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private Map<ClassDto, Label> renderWeek(List<ClassDto> week) {
        Map<ClassDto, Label> pendingLabels = new IdentityHashMap<>();
        weekGrid.getChildren().clear();
        weekLabel.setText(weekStart.format(WEEK_DATE) + " a " + weekStart.plusDays(6).format(WEEK_DATE));
        if (!loaded) {
            weekGrid.add(new Label(classesTable.getPlaceholder() instanceof Label label
                    ? label.getText() : "Carregando aulas..."), 0, 0, 4, 1);
            return pendingLabels;
        }
        Period[] periods = Period.values();
        weekGrid.add(weekHeading("Dia"), 0, 0);
        for (int column = 0; column < periods.length; column++) {
            weekGrid.add(weekHeading(periods[column].toString()), column + 1, 0);
        }
        LocalDateTime now = LocalDateTime.now();
        for (int offset = 0; offset < 7; offset++) {
            LocalDate date = weekStart.plusDays(offset);
            int row = offset + 1;
            Label day = weekHeading(date.format(DAY_HEADING));
            if (date.equals(now.toLocalDate())) {
                day.getStyleClass().add("box-lower-title");
            }
            weekGrid.add(day, 0, row);
            var lessons = week.stream().filter(lesson -> date.equals(ClassSchedule.dateOf(lesson))).toList();
            for (int column = 0; column < periods.length; column++) {
                Period period = periods[column];
                VBox slot = new VBox(6);
                for (ClassDto lesson : lessons) {
                    if (lesson.session() == period || (column == 0 && lesson.session() == null)) {
                        slot.getChildren().add(createCalendarCard(lesson, now, pendingLabels));
                    }
                }
                if (slot.getChildren().isEmpty()) {
                    slot.getChildren().add(new Label("—"));
                }
                weekGrid.add(slot, column + 1, row);
            }
        }
        return pendingLabels;
    }

    private Label weekHeading(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.getStyleClass().add("box-lower-sub-title");
        return label;
    }

    private VBox createCalendarCard(ClassDto lesson, LocalDateTime now, Map<ClassDto, Label> pendingLabels) {
        Label course = weekHeading(lesson.course() == null || lesson.course().name() == null
                ? "Curso não informado" : lesson.course().name());
        Label time = new Label(lesson.start() == null || lesson.finish() == null
                ? "Horário não informado" : lesson.start() + " – " + lesson.finish());
        time.setWrapText(true);
        Label status = new Label(lesson.statusClass() == null ? "" : lesson.statusClass().toString());
        status.setWrapText(true);
        var schedule = ClassSchedule.of(lesson);
        boolean canOpen = lesson.id() != null && lesson.course() != null && lesson.course().id() != null;
        if (canOpen && lesson.statusClass() == StatusClass.ACTIVE && schedule != null && !schedule.end().isAfter(now)) {
            status.setText("Verificando chamada...");
            pendingLabels.put(lesson, status);
        }
        Button open = new Button("Abrir chamada");
        open.getStyleClass().addAll("icon-button", "calendar-open");
        open.setWrapText(true);
        open.setDisable(!canOpen);
        open.setOnAction(event -> {
            try {
                ClassesActionsCell.openAttendance(open.getScene(), lesson, this::applyFilters);
            } catch (IOException failure) {
                status.setText("Não foi possível abrir a chamada.");
            }
        });
        VBox card = new VBox(5, course, time, status, open);
        if (lesson.session() == null) {
            card.getChildren().add(2, new Label("Turno não informado"));
        }
        card.getStyleClass().add("box");
        card.setStyle("-fx-padding: 8;");
        return card;
    }

    private void updatePresenceAverage(List<ClassDto> classes, Map<ClassDto, Label> pendingLabels) {
        long requestVersion = ++presenceRequestVersion;
        List<CompletableFuture<List<PresenceDto>>> requests = new ArrayList<>();

        for (ClassDto courseClass : classes) {
            if (courseClass.id() == null || courseClass.course() == null || courseClass.course().id() == null) {
                continue;
            }
            var request = classService.findAllPresences(courseClass.course().id(), courseClass.id());
            requests.add(request);
            Label label = pendingLabels.get(courseClass);
            if (label != null) {
                request.whenComplete((presences, failure) -> Platform.runLater(() -> {
                    if (requestVersion != presenceRequestVersion) {
                        return;
                    }
                    if (failure != null) {
                        label.setText("Chamada indisponível");
                    } else if (presences.stream().noneMatch(item -> item.status() != null)) {
                        label.setText("Chamada pendente");
                        label.getStyleClass().add("calendar-pending");
                    } else {
                        label.setText("Chamada registrada");
                    }
                }));
            }
        }

        CompletableFuture.allOf(requests.toArray(new CompletableFuture<?>[0]))
                .whenComplete((ignored, failure) -> Platform.runLater(() -> {

                    if (requestVersion != presenceRequestVersion) {
                        return;
                    }

                    if (failure != null) {
                        presence.setText("-");
                        return;
                    }

                    List<PresenceDto> collected = new ArrayList<>();

                    for (CompletableFuture<List<PresenceDto>> request : requests) {
                        List<PresenceDto> classPresences = request.join();
                        collected.addAll(classPresences);
                    }

                    if (collected.isEmpty()) {
                        presence.setText("-");
                        return;
                    }

                    int presenceCount = 0;
                    for (PresenceDto presence : collected) {
                        if (presence.status() != null && presence.status() == PresenceStatus.PRESENT) {
                            presenceCount++;
                        }
                    }

                    double result = (double) (presenceCount * 100) / collected.size();
                    DecimalFormat df = new DecimalFormat("0.00");
                    String formatedResult = df.format(result);
                    presence.setText(formatedResult + "%");

                }));
    }

    private void showLoadError(Throwable failure) {
        presenceRequestVersion++;
        loaded = false;
        Throwable cause = failure;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = "Não foi possível carregar as aulas.";
        if (cause instanceof ApiException exception && exception.getStatusCode() == 401) {
            message = "Sessão inválida ou expirada. Entre novamente.";
        }
        classesTable.getItems().clear();
        allClasses = List.of();
        presence.setText("—");
        classesTable.setPlaceholder(new Label(message));
        if (showCalendar.isSelected()) {
            renderWeek(List.of());
        }
    }

    @FXML
    private void onClearFiltersClick() {
        courseField.setValue(null);
        dateFilter.setValue(null);
        periodFilter.setValue(null);
        onCurrentWeek();
    }
}
