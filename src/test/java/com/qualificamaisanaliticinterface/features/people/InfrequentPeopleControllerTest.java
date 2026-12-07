package com.qualificamaisanaliticinterface.features.people;

import com.qualificamaisanaliticinterface.features.people.dto.PersonDto;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;

import static com.qualificamaisanaliticinterface.features.people.PersonTestSupport.fx;
import static com.qualificamaisanaliticinterface.features.people.PersonTestSupport.person;
import static com.qualificamaisanaliticinterface.features.people.PersonTestSupport.startFx;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InfrequentPeopleControllerTest {

    @BeforeAll
    static void startJavaFx() {
        startFx();
    }

    @Test
    void disablesMarkingWhenTheApiDoesNotReportInfrequency() throws Exception {
        fx(() -> {
            FXMLLoader view = load(person(), (id, infrequent) -> {
                throw new AssertionError("A API precisa retornar o atributo infrequent.");
            });
            assertTrue(peopleTable(view).getItems().isEmpty());
            assertTrue(changeStatusButton(view).isDisabled());
            assertTrue(((CheckBox) view.getNamespace().get("showAllPeople")).isDisabled());
            Label error = (Label) view.getNamespace().get("errorLabel");
            assertTrue(error.isVisible());
            assertTrue(error.getText().contains("Atualize a API"));
            return null;
        });
    }

    @Test
    void addsMarkOnlyAfterTheServerConfirms() throws Exception {
        verifyUpdateAfterConfirmation(false);
    }

    @Test
    void removesMarkOnlyAfterTheServerConfirms() throws Exception {
        verifyUpdateAfterConfirmation(true);
    }

    private void verifyUpdateAfterConfirmation(boolean initiallyMarked) throws Exception {
        PersonDto person = new PersonDto(7L, "Ana Silva", null, "12345678901", null, null, null, null,
                null, null, null, null, null, initiallyMarked);
        CompletableFuture<Void> saved = new CompletableFuture<>();

        FXMLLoader view = fx(() -> {
            FXMLLoader window = load(person, (id, infrequent) -> {
                assertEquals(person.id(), id);
                assertEquals(!initiallyMarked, infrequent);
                return saved;
            });
            TableView<PersonDto> people = peopleTable(window);
            assertEquals(initiallyMarked, people.getItems().contains(person));
            CheckBox showAll = (CheckBox) window.getNamespace().get("showAllPeople");
            showAll.setSelected(true);
            TextField search = (TextField) window.getNamespace().get("searchField");
            search.setText("inexistente");
            assertTrue(people.getItems().isEmpty());
            search.setText(person.cpf());
            assertEquals(List.of(person), people.getItems());
            people.getSelectionModel().select(0, people.getColumns().getFirst());
            Button changeStatus = changeStatusButton(window);
            assertEquals(initiallyMarked ? "Remover marcação" : "Marcar como infrequente", changeStatus.getText());
            changeStatus.fire();
            assertTrue(changeStatus.isDisabled());
            showAll.setSelected(false);
            assertEquals(initiallyMarked, people.getItems().contains(person));
            return window;
        });

        saved.complete(null);

        fx(() -> {
            assertEquals(!initiallyMarked, peopleTable(view).getItems().contains(person));
            return null;
        });
    }

    private static FXMLLoader load(PersonDto person, BiFunction<Long, Boolean, CompletableFuture<Void>> save)
            throws IOException {
        FXMLLoader loader = new FXMLLoader(InfrequentPeopleControllerTest.class.getResource(
                "/views/pages/people/infrequent-people.fxml"));
        loader.load();
        InfrequentPeopleController controller = loader.getController();
        controller.setPeople(List.of(person), save);
        return loader;
    }

    @SuppressWarnings("unchecked")
    private static TableView<PersonDto> peopleTable(FXMLLoader loader) {
        return (TableView<PersonDto>) loader.getNamespace().get("peopleTable");
    }

    private static Button changeStatusButton(FXMLLoader loader) {
        return (Button) loader.getNamespace().get("changeStatusButton");
    }
}
