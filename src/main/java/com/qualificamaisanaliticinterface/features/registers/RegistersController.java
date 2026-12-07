package com.qualificamaisanaliticinterface.features.registers;

import com.qualificamaisanaliticinterface.api.ApiException;
import com.qualificamaisanaliticinterface.features.enuns.StatusRegister;
import com.qualificamaisanaliticinterface.navigation.Navigator;
import com.qualificamaisanaliticinterface.features.courses.dto.CourseDto;
import com.qualificamaisanaliticinterface.features.registers.dto.RegisterDto;
import com.qualificamaisanaliticinterface.session.UserSession;
import com.qualificamaisanaliticinterface.utils.TextUtils;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.*;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletionException;

import static com.qualificamaisanaliticinterface.utils.TextUtils.configureEmptyText;

public class RegistersController {
    private final RegisterService registerService;
    private List<RegisterDto> allRegisters = List.of();
    @FXML private javafx.scene.layout.VBox noticeBox;
    @FXML private Label noticeTitle;
    @FXML private ListView<RegisterDto> noticeList;
    @FXML private Button sheetsPendingButton;
    private boolean loaded;
    private int loadGeneration;

    public RegistersController() {
        this(new RegisterService());
    }

    RegistersController(RegisterService registerService) {
        this.registerService = registerService;
    }

    @FXML
    public TableView<RegisterDto> registersTable;
    @FXML
    public TableColumn<RegisterDto, String> cpfsColumn;
    @FXML
    public TableColumn<RegisterDto, String> namesColumn;
    @FXML
    public TableColumn<RegisterDto, String> courseColumn;
    @FXML
    public TableColumn<RegisterDto, String> dateColumn;
    @FXML
    public TableColumn<RegisterDto, String> statusColumn;
    @FXML
    public TableColumn<RegisterDto, Void> actionsColumn;
    @FXML
    public Label totalRegistersLabel;
    @FXML
    public TextField searchField;
    @FXML
    public ComboBox<CourseDto> courseFilter;
    @FXML
    public ComboBox<StatusRegister> statusFilter;
    @FXML
    public Button refresh;

    @FXML
    private void initialize() {
        sheetsPendingButton.managedProperty().bind(sheetsPendingButton.visibleProperty());
        sheetsPendingButton.setVisible(canManageSheetsPending());
        noticeBox.managedProperty().bind(noticeBox.visibleProperty());
        noticeList.setCellFactory(list -> new VacancyNoticeCell());
        TextUtils.configureCopy(registersTable);
        cpfsColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().person().cpf()));
        namesColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().person().fullName()));
        courseColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().courseOfInterest().name()));
        dateColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                TextUtils.formatDateOrDateTime(cell.getValue().registerDate())));
        statusColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                cell.getValue().status() == null ? "Não informado" : cell.getValue().status().toString()));
        actionsColumn.setCellFactory(column -> new RegisterActionsCell(this::loadRegisters));
        statusFilter.getItems().setAll(StatusRegister.values());
        configureEmptyText(courseFilter, "Todos os cursos");
        configureEmptyText(statusFilter, "Todas as situações");
        loadRegisters();
    }

    private void loadRegisters() {
        int generation = ++loadGeneration;
        registersTable.setPlaceholder(new Label("Carregando inscrições..."));
        registerService.findAll().whenComplete((registers, failure) -> Platform.runLater(() -> {
            if (generation != loadGeneration) return;
            if (failure != null) {
                showLoadError(failure);
                return;
            }
            allRegisters = registers;
            var notices = registers.stream().filter(r -> r.status() == StatusRegister.ACTIVE
                    && r.vacancyNoticeId() != null).toList();
            noticeList.getItems().setAll(notices);
            noticeTitle.setText(notices.size() == 1 ? "Vaga liberada" : "Vagas liberadas · " + notices.size());
            noticeList.setPrefHeight(Math.min(3, notices.size()) * noticeList.getFixedCellSize());
            noticeBox.setVisible(!notices.isEmpty());
            loaded = true;
            CourseDto selectedCourse = courseFilter.getValue();
            courseFilter.getItems().setAll(allRegisters.stream()
                    .map(RegisterDto::courseOfInterest).distinct().toList());
            courseFilter.setValue(selectedCourse == null ? null : courseFilter.getItems().stream()
                    .filter(course -> course.id().equals(selectedCourse.id())).findFirst().orElse(null));
            totalRegistersLabel.setText(String.valueOf(allRegisters.size()));
            onSearchClick();
        }));
    }

    @FXML
    public void onNewRegisterClick() throws IOException {
        Navigator.openForm(registersTable.getScene(), "/views/pages/registers/register-form.fxml",
                (RegisterFormController controller) -> controller.setOnAdded(this::loadRegisters));
    }

    @FXML
    private void onSheetsPendingClick() throws IOException {
        if (canManageSheetsPending()) {
            Navigator.openForm(registersTable.getScene(), "/views/pages/registers/sheets-pending.fxml",
                    (SheetsPendingController controller) -> controller.setOnImported(this::loadRegisters));
        }
    }

    private boolean canManageSheetsPending() {
        var session = UserSession.current();
        return session != null && session.user() != null && "ADMIN".equals(session.user().role());
    }

    @FXML
    public void onSearchClick() {
        if (!loaded) return;
        String search = searchField.getText().strip().toLowerCase(Locale.ROOT);
        String cpfSearch = search.replaceAll("\\D", "");
        CourseDto selectedCourse = courseFilter.getValue();
        StatusRegister selectedStatus = statusFilter.getValue();
        List<RegisterDto> filtered = allRegisters.stream()
                .filter(register -> search.isBlank()
                        || register.person().fullName().toLowerCase(Locale.ROOT).contains(search)
                        || (!cpfSearch.isBlank() && register.person().cpf().contains(cpfSearch)))
                .filter(register -> selectedCourse == null
                        || register.courseOfInterest().id().equals(selectedCourse.id()))
                .filter(register -> selectedStatus == null || register.status() == selectedStatus)
                .toList();
        registersTable.getItems().setAll(filtered);
        registersTable.setPlaceholder(new Label(allRegisters.isEmpty()
                ? "Nenhuma inscrição cadastrada." : "Nenhuma inscrição encontrada para esses filtros."));
    }

    @FXML
    public void onClearFiltersClick() {
        searchField.clear();
        courseFilter.setValue(null);
        statusFilter.setValue(null);
        onSearchClick();
    }

    private class VacancyNoticeCell extends ListCell<RegisterDto> {
        @Override
        protected void updateItem(RegisterDto register, boolean empty) {
            super.updateItem(register, empty);
            if (empty || register == null) {
                setGraphic(null);
                return;
            }
            String phone = register.person().personalPhone();
            if (phone == null || phone.isBlank()) phone = register.person().familyPhone();
            Label name = new Label(register.person().fullName());
            name.getStyleClass().add("vacancy-name");
            String courseName = register.courseOfInterest().name();
            Label course = new Label(courseName);
            course.getStyleClass().add("vacancy-contact");
            boolean hasPhone = phone != null && !phone.isBlank();
            boolean whatsapp = Boolean.TRUE.equals(register.person().personalPhoneHasWhatsapp())
                    && hasPhone && phone.equals(register.person().personalPhone());
            String phoneLabel = whatsapp ? "WhatsApp" : "Telefone";
            Label contact = new Label(hasPhone ? phoneLabel + ": " + phone : "Telefone não informado");
            contact.getStyleClass().add("vacancy-contact");
            MenuButton copy = new MenuButton("Copiar");
            copy.getStyleClass().addAll("vacancy-action", "vacancy-copy");
            copy.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            copy.getItems().addAll(copyItem("Nome", name.getText()), copyItem("Curso", courseName));
            if (hasPhone) copy.getItems().add(copyItem(phoneLabel, phone));
            copy.getItems().add(copyItem("Todos os dados", String.join("\n", name.getText(), courseName, contact.getText())));
            var details = new javafx.scene.layout.GridPane();
            details.setHgap(12);
            Label[] values = {name, course, contact};
            String[] titles = {"Participante", "Curso", phoneLabel};
            contact.setText(hasPhone ? phone : "Não informado");
            for (int i = 0; i < values.length; i++) {
                var column = new javafx.scene.layout.ColumnConstraints();
                column.setPercentWidth(i == 0 ? 40 : 30);
                details.getColumnConstraints().add(column);
                Label title = new Label(titles[i]);
                title.getStyleClass().add("vacancy-field-title");
                values[i].setTooltip(new Tooltip(values[i].getText()));
                var field = new javafx.scene.layout.VBox(3, title, values[i]);
                field.setMinWidth(0);
                details.add(field, i, 0);
            }
            details.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            details.setMinWidth(0);
            javafx.scene.layout.HBox.setHgrow(details, javafx.scene.layout.Priority.ALWAYS);
            Button acknowledge = new Button("Marcar como avisado");
            acknowledge.getStyleClass().add("vacancy-action");
            acknowledge.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            acknowledge.setOnAction(event -> {
                acknowledge.setDisable(true);
                registerService.acknowledgeVacancy(register).whenComplete((unused, error) -> Platform.runLater(() -> {
                    if (error == null) {
                        loadRegisters();
                    } else {
                        acknowledge.setDisable(false);
                        new Alert(Alert.AlertType.ERROR, "Não foi possível registrar o aviso. Tente novamente.").show();
                    }
                }));
            });
            var row = new javafx.scene.layout.HBox(12, details, copy, acknowledge);
            javafx.scene.layout.HBox.setMargin(acknowledge, new javafx.geometry.Insets(0, 0, 0, 20));
            row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            row.prefWidthProperty().bind(widthProperty().subtract(24));
            setGraphic(row);
        }
    }

    private MenuItem copyItem(String label, String value) {
        MenuItem item = new MenuItem(label);
        item.getStyleClass().add("vacancy-copy-item");
        item.setOnAction(event -> {
            var content = new javafx.scene.input.ClipboardContent();
            content.putString(value);
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
        });
        return item;
    }

    private void showLoadError(Throwable failure) {
        loaded = false;
        noticeBox.setVisible(false);
        Throwable cause = failure;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = "Não foi possível carregar as inscrições.";
        if (cause instanceof ApiException exception && exception.getStatusCode() == 401) {
            message = "Sessão inválida ou expirada. Entre novamente.";
        }
        registersTable.getItems().clear();
        allRegisters = List.of();
        totalRegistersLabel.setText("—");
        registersTable.setPlaceholder(new Label(message));
    }
}
