package com.qualificamaisanaliticinterface.features.people;

import com.qualificamaisanaliticinterface.features.people.dto.PersonDto;
import com.qualificamaisanaliticinterface.utils.TextUtils;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

public class InfrequentPeopleController {

    private List<PersonDto> people = List.of();
    private Set<Long> markedIds = Set.of();
    private boolean loaded;
    private boolean saving;
    private BiFunction<Long, Boolean, CompletableFuture<Void>> saveToServer;

    @FXML
    private TableView<PersonDto> peopleTable;
    @FXML
    private TableColumn<PersonDto, String> nameColumn;
    @FXML
    private TableColumn<PersonDto, String> cpfColumn;
    @FXML
    private TableColumn<PersonDto, String> phoneColumn;
    @FXML
    private TableColumn<PersonDto, String> statusColumn;
    @FXML
    private TextField searchField;
    @FXML
    private CheckBox showAllPeople;
    @FXML
    private Button changeStatusButton;
    @FXML
    private Label errorLabel;

    @FXML
    private void initialize() {
        TextUtils.configureCopy(peopleTable);
        nameColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().fullName()));
        cpfColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().cpf()));
        phoneColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().personalPhone()));
        statusColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                isInfrequent(cell.getValue()) ? "Infrequente" : "Sem marcação"));
        searchField.textProperty().addListener((observable, previous, current) -> refreshPeople());
        showAllPeople.selectedProperty().addListener((observable, previous, current) -> refreshPeople());
        peopleTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, current) -> updateStatusButton());
        errorLabel.managedProperty().bind(errorLabel.visibleProperty());
        updateStatusButton();
    }

    void loadPeople(PersonService service) {
        peopleTable.setPlaceholder(new Label("Carregando pessoas..."));
        service.findAll().whenComplete((people, failure) -> Platform.runLater(() -> {
            if (failure != null) {
                showLoadError("Não foi possível carregar as pessoas.", failure);
                return;
            }
            setPeople(people, service::updateInfrequency);
        }));
    }

    void setPeople(List<PersonDto> people, BiFunction<Long, Boolean, CompletableFuture<Void>> saveToServer) {
        this.people = people.stream()
                .filter(person -> person.id() != null && person.id() > 0)
                .toList();
        if (this.people.stream().anyMatch(person -> person.infrequent() == null)) {
            showLoadError("Atualize a API do Qualifica+ para gerenciar pessoas infrequentes.", null);
            return;
        }
        this.saveToServer = saveToServer;
        markedIds = this.people.stream()
                .filter(person -> Boolean.TRUE.equals(person.infrequent()))
                .map(PersonDto::id)
                .collect(Collectors.toCollection(HashSet::new));
        loaded = true;
        refreshPeople();
    }

    private void showLoadError(String message, Throwable failure) {
        searchField.setDisable(true);
        showAllPeople.setDisable(true);
        peopleTable.setPlaceholder(new Label("Lista indisponível."));
        showError(message, failure);
    }

    private void refreshPeople() {
        if (!loaded) {
            return;
        }

        String search = searchField.getText().strip().toLowerCase(Locale.ROOT);
        boolean showAll = showAllPeople.isSelected();
        List<PersonDto> visiblePeople = people.stream()
                .filter(person -> showAll || isInfrequent(person))
                .filter(person -> Objects.toString(person.fullName(), "").toLowerCase(Locale.ROOT).contains(search)
                        || Objects.toString(person.cpf(), "").contains(search))
                .toList();
        peopleTable.getSelectionModel().clearSelection();
        peopleTable.getItems().setAll(visiblePeople);
        peopleTable.sort();
        peopleTable.setPlaceholder(new Label(!showAll && search.isEmpty()
                ? "Nenhuma pessoa marcada como infrequente."
                : "Nenhuma pessoa encontrada."));
        updateStatusButton();
    }

    private boolean isInfrequent(PersonDto person) {
        return markedIds.contains(person.id());
    }

    private void updateStatusButton() {
        PersonDto selected = peopleTable.getSelectionModel().getSelectedItem();
        changeStatusButton.setDisable(selected == null || saving);
        if (saving) {
            changeStatusButton.setText("Salvando…");
            return;
        }
        boolean remove = selected == null ? !showAllPeople.isSelected() : isInfrequent(selected);
        changeStatusButton.setText(remove ? "Remover marcação" : "Marcar como infrequente");
    }

    @FXML
    private void onChangeStatusClick() {
        PersonDto selected = peopleTable.getSelectionModel().getSelectedItem();
        if (selected == null || saving) {
            return;
        }
        long id = selected.id();
        boolean infrequent = !isInfrequent(selected);
        errorLabel.setVisible(false);
        saving = true;
        updateStatusButton();
        saveToServer.apply(id, infrequent).whenComplete((ignored, failure) -> Platform.runLater(() -> {
            saving = false;
            if (failure == null) {
                applySavedStatus(id, infrequent);
            } else {
                updateStatusButton();
                showError("Não foi possível salvar a alteração no servidor. Tente novamente.", failure);
            }
        }));
    }

    private void applySavedStatus(long id, boolean infrequent) {
        if (infrequent) {
            markedIds.add(id);
        } else {
            markedIds.remove(id);
        }
        refreshPeople();
    }

    private void showError(String message, Throwable exception) {
        if (exception != null) {
            System.getLogger(InfrequentPeopleController.class.getName())
                    .log(System.Logger.Level.WARNING, message, exception);
        }
        errorLabel.setText(message);
        errorLabel.setVisible(true);
    }

    @FXML
    private void onCloseClick() {
        peopleTable.getScene().getWindow().hide();
    }
}
