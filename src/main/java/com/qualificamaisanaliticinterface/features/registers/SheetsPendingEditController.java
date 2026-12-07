package com.qualificamaisanaliticinterface.features.registers;

import com.qualificamaisanaliticinterface.features.courses.CourseService;
import com.qualificamaisanaliticinterface.features.enuns.Disabilities;
import com.qualificamaisanaliticinterface.features.enuns.Education;
import com.qualificamaisanaliticinterface.features.enuns.Gender;
import com.qualificamaisanaliticinterface.features.enuns.WorkState;
import com.qualificamaisanaliticinterface.features.registers.dto.SheetsPendingDto.*;
import com.qualificamaisanaliticinterface.utils.FormValidation;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static com.qualificamaisanaliticinterface.features.registers.SheetsPendingService.message;
import static com.qualificamaisanaliticinterface.features.registers.SheetsPendingService.status;

public class SheetsPendingEditController {
    private static final CourseOption NO_COURSE = new CourseOption("", "Sem curso selecionado");

    private record CourseOption(String id, String label) {
        @Override public String toString() { return label; }
    }

    private record Field(Control control, Supplier<String> read, Consumer<String> write) {}

    private final CourseService courses;
    private final FormValidation validation = new FormValidation();
    private final Map<String, Field> fields = new LinkedHashMap<>();
    private final Map<String, String> baseline = new LinkedHashMap<>();
    private final ComboBox<CourseOption> course = new ComboBox<>();

    private SheetsPendingService service;
    private long id;
    private Detail detail;
    private boolean busy;
    private boolean reloadRequired;
    private boolean removed;
    private Runnable onPendingChanged;
    private Consumer<ImportResult> onImported;

    @FXML private Label source;
    @FXML private GridPane form;
    @FXML private Label feedback;
    @FXML private Label courseFeedback;
    @FXML private Hyperlink retryCourses;
    @FXML private Button saveButton;
    @FXML private Button reloadButton;
    @FXML private Button closeButton;

    public SheetsPendingEditController() {
        this(new CourseService());
    }

    SheetsPendingEditController(CourseService courses) {
        this.courses = courses;
    }

    @FXML
    private void initialize() {
        TextField courseName = text("courseName", "Curso informado no Sheets", 0, 0);
        courseName.setEditable(false);
        course.setVisibleRowCount(8);
        course.setDisable(true);
        addField("courseId", "Curso cadastrado", new Field(course, () -> course.getValue().id(), this::selectCourse), 1, 0);
        course.getItems().setAll(NO_COURSE);
        course.setValue(NO_COURSE);

        text("fullName", "Nome completo", 0, 1);
        text("socialName", "Nome social", 1, 1);
        text("cpf", "CPF", 0, 2);
        text("email", "E-mail", 1, 2);
        text("personalPhone", "Telefone pessoal", 0, 3);
        text("familyPhone", "Telefone familiar", 1, 3);
        choices("personalPhoneHasWhatsapp", "Telefone pessoal tem WhatsApp?", List.of("Sim", "Não"), 0, 4);
        choices("gender", "Gênero", descriptions(Gender.values()), 1, 4);
        choices("education", "Escolaridade", descriptions(Education.values()), 0, 5);
        choices("workState", "Situação de trabalho", descriptions(WorkState.values()), 1, 5);
        text("street", "Rua", 0, 6);
        text("number", "Número", 1, 6);
        text("neighborhood", "Bairro", 0, 7);
        TextField registerDate = text("registerDate", "Data da inscrição", 1, 7);
        registerDate.setPromptText("AAAA-MM-DD ou AAAA-MM-DDThh:mm:ss");

        TextArea disabilities = new TextArea();
        disabilities.setWrapText(true);
        disabilities.setPrefRowCount(2);
        disabilities.setPromptText("Separe as opções por vírgula");
        addText("disabilities", "Deficiências", disabilities, 0, 8);
        Label options = new Label(String.join(", ", descriptions(Disabilities.values()))
                + ". Use Nenhuma ou Sem Declaração separadamente.");
        options.setWrapText(true);
        options.setMinHeight(VBox.USE_PREF_SIZE);
        VBox instructions = new VBox(4, new Label("Opções de deficiência"), options);
        form.add(instructions, 1, 8);

        reloadButton.managedProperty().bind(reloadButton.visibleProperty());
        retryCourses.managedProperty().bind(retryCourses.visibleProperty());
        courseFeedback.managedProperty().bind(courseFeedback.textProperty().isNotEmpty());
        feedback.managedProperty().bind(feedback.textProperty().isNotEmpty());
        updateControls();
    }

    void open(SheetsPendingService service, long id, Runnable onPendingChanged, Consumer<ImportResult> onImported) {
        this.service = service;
        this.id = id;
        this.onPendingChanged = onPendingChanged;
        this.onImported = onImported;
        loadDetail(Map.of());
        onRetryCoursesClick();
    }

    private void loadDetail(Map<String, String> drafts) {
        setBusy(true);
        feedback.setText("");
        if (detail == null) source.setText("Carregando pendência...");
        service.find(id).whenComplete((latest, failure) -> Platform.runLater(() -> {
            if (failure != null) {
                if (detail == null) source.setText("Pendência de inscrição");
                removed = status(failure) == 404;
                reloadRequired = !removed;
                feedback.setText(message(failure, "Não foi possível carregar a pendência."));
                if (removed) onPendingChanged.run();
            } else {
                boolean reloaded = detail != null;
                applyDetail(latest);
                drafts.forEach((key, value) -> fields.get(key).write().accept(value));
                showFieldErrors();
                reloadRequired = false;
                if (reloaded) {
                    feedback.setText("Dados atualizados e suas alterações mantidas. Revise o formulário antes de salvar.");
                }
            }
            setBusy(false);
        }));
    }

    @FXML
    private void onRetryCoursesClick() {
        retryCourses.setVisible(false);
        courseFeedback.setText("Carregando cursos...");
        courses.findAll().whenComplete((available, failure) -> Platform.runLater(() -> {
            if (failure != null) {
                courseFeedback.setText(message(failure, "Não foi possível carregar os cursos."));
                retryCourses.setVisible(true);
                return;
            }
            String selected = course.getValue().id();
            course.getItems().setAll(NO_COURSE);
            course.getItems().addAll(available.stream()
                    .map(item -> new CourseOption(item.id().toString(), item + " (#" + item.id() + ")"))
                    .toList());
            selectCourse(selected);
            if (detail != null && selected.equals(baseline.get("courseId"))) {
                String errors = detail.errors().stream().filter(error -> "courseId".equals(error.field()))
                        .map(FieldError::message).collect(Collectors.joining("\n"));
                validation.check(course, errors.isEmpty(), errors);
            }
            course.setDisable(false);
            courseFeedback.setText("");
        }));
    }

    @FXML
    private void onSaveClick() {
        if (busy || detail == null || reloadRequired || removed) return;
        setBusy(true);
        feedback.setText("");
        Map<String, String> patch = changes();
        patch.computeIfPresent("disabilities", (key, value) -> value.replaceAll("[;\\r\\n]+", ", "));
        service.correct(id, new Change(detail.version(), patch)).whenComplete((correction, failure) ->
                Platform.runLater(() -> {
                    setBusy(false);
                    if (failure != null) {
                        handleSaveFailure(failure);
                    } else if (correction.status() == Status.ERROR) {
                        applyDetail(correction.pending());
                        showFieldErrors();
                        feedback.setText("Alterações salvas. Corrija os campos destacados para concluir.");
                        onPendingChanged.run();
                    } else if (correction.status() == Status.IMPORTED) {
                        onImported.accept(correction.result());
                        onCloseClick();
                    }
                }));
    }

    private void handleSaveFailure(Throwable failure) {
        String text = message(failure, "Não foi possível salvar a pendência.");
        if (status(failure) == 409) {
            reloadRequired = true;
            text += "\nRecarregue a pendência antes de tentar salvar novamente.";
        }
        if (status(failure) == 404) onPendingChanged.run();
        feedback.setText(text);
        updateControls();
    }

    private void applyDetail(Detail latest) {
        detail = latest;
        source.setText(latest.sourceTab() == null || latest.sourceTab().isBlank()
                ? "Linha " + latest.row() : latest.sourceTab() + " · Linha " + latest.row());
        fields.forEach((key, field) -> {
            String value = latest.fields().get(key);
            field.write().accept(value == null ? "" : value);
            baseline.put(key, field.read().get());
        });
    }

    private Map<String, String> changes() {
        Map<String, String> changes = new LinkedHashMap<>();
        fields.forEach((key, field) -> {
            String value = field.read().get();
            if (!"courseName".equals(key) && !value.equals(baseline.get(key))) changes.put(key, value);
        });
        return changes;
    }

    private void showFieldErrors() {
        validation.clear();
        var errors = detail.errors().stream().collect(Collectors.groupingBy(FieldError::field,
                LinkedHashMap::new, Collectors.mapping(FieldError::message, Collectors.joining("\n"))));
        errors.forEach((key, text) -> {
            Field field = fields.get(key);
            if (field != null) validation.check(field.control(), false, text);
        });
    }

    @FXML
    private void onReloadClick() {
        loadDetail(detail == null ? Map.of() : changes());
    }

    @FXML
    private void onCloseClick() {
        closeButton.getScene().getWindow().hide();
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        updateControls();
    }

    private void updateControls() {
        form.setDisable(busy || detail == null);
        saveButton.setDisable(busy || detail == null || reloadRequired || removed);
        closeButton.setDisable(busy);
        reloadButton.setVisible(reloadRequired);
        reloadButton.setDisable(busy);
    }

    private TextField text(String key, String label, int column, int row) {
        TextField input = new TextField();
        addText(key, label, input, column, row);
        return input;
    }

    private void addText(String key, String label, TextInputControl input, int column, int row) {
        addField(key, label, new Field(input, input::getText, input::setText), column, row);
    }

    private void choices(String key, String label, List<String> options, int column, int row) {
        ComboBox<String> input = new ComboBox<>();
        input.getItems().add("");
        input.getItems().addAll(options);
        input.setVisibleRowCount(7);
        addField(key, label, new Field(input, input::getValue, input::setValue), column, row);
    }

    private void addField(String key, String label, Field field, int column, int row) {
        field.control().setId(key);
        field.control().setMinWidth(0);
        field.control().setMaxWidth(Double.MAX_VALUE);
        Label title = new Label(label);
        title.setLabelFor(field.control());
        form.add(new VBox(4, title, field.control()), column, row);
        fields.put(key, field);
    }

    private void selectCourse(String value) {
        course.setValue(course.getItems().stream().filter(option -> option.id().equals(value))
                .findFirst().orElseGet(() -> new CourseOption(value, value)));
    }

    private static List<String> descriptions(Enum<?>[] options) {
        return Arrays.stream(options).map(Object::toString).toList();
    }
}
