package com.qualificamaisanaliticinterface.features.classes;

import com.qualificamaisanaliticinterface.utils.FormValidation;
import com.qualificamaisanaliticinterface.api.ApiException;
import com.qualificamaisanaliticinterface.features.classes.dto.ClassDto;
import com.qualificamaisanaliticinterface.features.enuns.PresenceStatus;
import com.qualificamaisanaliticinterface.features.enuns.StatusRegister;
import com.qualificamaisanaliticinterface.features.people.dto.PersonDto;
import com.qualificamaisanaliticinterface.features.registers.RegisterService;
import com.qualificamaisanaliticinterface.features.registers.dto.RegisterDto;
import com.qualificamaisanaliticinterface.utils.TextUtils;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.beans.InvalidationListener;
import javafx.collections.FXCollections;
import javafx.collections.ObservableMap;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public class ClassInfoController {
    private final FormValidation validation = new FormValidation();

    private final RegisterService registerService;
    private final ClassService classService;

    public ClassInfoController() {
        this(new RegisterService(), new ClassService());
    }

    ClassInfoController(RegisterService registerService, ClassService classService) {
        this.registerService = registerService;
        this.classService = classService;
    }
    @FXML
    public DialogPane infoDialogPane;
    @FXML
    public Label courseField;
    @FXML
    public Label dateField;
    @FXML
    public Label startField;
    @FXML
    public Label finishField;
    @FXML
    public TableView<PersonDto> peopleTable;
    @FXML
    public TableColumn<PersonDto, String> namesColumn;
    @FXML
    public TableColumn<PersonDto, Void> personActionsColumn;
    @FXML
    public Label info;
    @FXML
    public Button confirm;
    @FXML
    public Button close;
    @FXML
    private Button markPresent;

    private final ObservableMap<Long, PresenceStatus> presences = FXCollections.observableHashMap();
    private final Map<Long, PresenceStatus> savedPresences = new HashMap<>();

    private ClassDto classDto;
    private Runnable onSaved = () -> {};

    private boolean savingPresences;
    private double dragOffsetX;
    private double dragOffsetY;

    @FXML
    private void initialize() {
        presences.addListener((InvalidationListener) observable -> validation.clear());
        TextUtils.configureCopy(peopleTable);
        info.visibleProperty().bind(info.textProperty().isNotEmpty());
        info.managedProperty().bind(info.visibleProperty());
    }

    public void setClass(ClassDto classDto) {
        this.classDto = classDto;
        namesColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().fullName()));
        personActionsColumn.setCellFactory(column ->
                new ClassPresenceActionsCell(presences, savedPresences));
        courseField.setText(classDto.course().name());
        dateField.setText(TextUtils.formatDateOrDateTime(classDto.day(), "Não informada"));
        startField.setText(classDto.start());
        finishField.setText(classDto.finish());

        confirm.setDisable(true);
        markPresent.setDisable(true);
        peopleTable.setDisable(true);
        var peopleRequest = getPeople(classDto.course().id());
        var presenceRequest = classService.findAllPresences(classDto.course().id(), classDto.id());
        CompletableFuture.allOf(peopleRequest, presenceRequest).whenComplete((ignored, failure) ->
                Platform.runLater(() -> {
                    if (peopleRequest.isCompletedExceptionally()) {
                        showLoadError(failure);
                        return;
                    }
                    var people = peopleRequest.join();
                    if (failure != null) {
                        info.setText("Não foi possível carregar as presenças.");
                        return;
                    }
                    savedPresences.clear();
                    presences.clear();
                    presenceRequest.join().stream().filter(dto -> dto.person() != null)
                            .forEach(dto -> savedPresences.put(dto.person().id(), dto.status()));
                    savedPresences.forEach((id, status) -> {
                        if (status != null) {
                            presences.put(id, status);
                        }
                    });
                    peopleTable.getItems().setAll(people);
                    peopleTable.refresh();
                    peopleTable.setDisable(false);
                    markPresent.setDisable(people.isEmpty());
                    confirm.setDisable(false);
                }));
    }

    @FXML
    private void onMarkPresent() {
        peopleTable.getItems().forEach(person -> presences.putIfAbsent(person.id(), PresenceStatus.PRESENT));
        peopleTable.refresh();
    }

    void setOnSaved(Runnable onSaved) {
        this.onSaved = onSaved;
    }

    public CompletableFuture<List<PersonDto>> getPeople(Long courseId) {
        return registerService.findAll().thenApply(registerDto -> registerDto.stream()
                .filter(register ->
                        register.courseOfInterest().id().equals(courseId))
                .filter(register ->
                        register.status() == StatusRegister.ACTIVE)
                .map(RegisterDto::person)
                .toList());
    }

    @FXML
    private void onSavePresencesClick() {
        if (savingPresences) {
            return;
        }
        if (presences.isEmpty()) {
            validation.check(peopleTable, false, "Marque pelo menos uma presença.");
            validation.resize(infoDialogPane);
            return;
        }
        Map<Long, PresenceStatus> selections = Map.copyOf(presences);
        Long courseClassId = classDto.id();
        savingPresences = true;
        info.setText("");
        infoDialogPane.getContent().setDisable(true);

        List<Long> savedIds = new ArrayList<>();

        CompletableFuture<Void> sending = CompletableFuture.completedFuture(null);

        for (var entry : selections.entrySet()) {
            Long personId = entry.getKey();
            PresenceStatus current = entry.getValue();
            PresenceStatus saved = savedPresences.get(personId);

            if (current == saved) {
                continue;
            }

            boolean alreadySaved = savedPresences.containsKey(personId);

            sending = sending.thenCompose(ignored -> {
                CompletableFuture<String> request = alreadySaved
                        ? classService.updatePresence(personId, courseClassId, current)
                        : classService.addPresence(personId, courseClassId, current);

                return request.thenAccept(response -> savedIds.add(personId));
            });
        }
        sending.whenComplete((result, failure) -> Platform.runLater(() -> {
            savingPresences = false;
            infoDialogPane.getContent().setDisable(false);

            savedIds.forEach(personId ->
                    savedPresences.put(personId, selections.get(personId))
            );
            if (!savedIds.isEmpty()) {
                onSaved.run();
            }
            if (failure != null){
                peopleTable.refresh();
                Throwable cause = failure;
                while (cause instanceof CompletionException && cause.getCause() != null){
                    cause = cause.getCause();
                }

                String message = cause.getMessage()
                        == null ? "Não foi possivel salvar todas as presenças." : cause.getMessage();

                info.setText("Envios confirmados: " + savedIds.size() + ". " + message
                        + " As escolhas pendentes foram mantidas");
                return;
            }
            close.getScene().getWindow().hide();
        }));
    }

    private void showLoadError(Throwable failure) {
        Throwable cause = failure;
        while (cause instanceof CompletionException
                && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = "Não foi possível carregar as pessoas.";

        if (cause instanceof ApiException apiException
                && apiException.getStatusCode() == 401) {
            message = "Sessão inválida ou expirada. Entre novamente.";
        }
        peopleTable.setPlaceholder(new Label(message));
        info.setText(message);
    }

    @FXML
    private void onClickCancel() {
        close.getScene().getWindow().hide();
    }

    @FXML
    private void onDragPressed(MouseEvent event) {
        Window window = infoDialogPane.getScene().getWindow();
        dragOffsetX = event.getScreenX() - window.getX();
        dragOffsetY = event.getScreenY() - window.getY();
    }

    @FXML
    private void onDragMoved(MouseEvent event) {
        Window window = infoDialogPane.getScene().getWindow();
        window.setX(event.getScreenX() - dragOffsetX);
        window.setY(event.getScreenY() - dragOffsetY);
    }
}
