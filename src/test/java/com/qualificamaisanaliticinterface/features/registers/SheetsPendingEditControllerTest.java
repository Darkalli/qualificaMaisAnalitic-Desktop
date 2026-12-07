package com.qualificamaisanaliticinterface.features.registers;

import com.google.gson.JsonObject;
import com.qualificamaisanaliticinterface.AuthTestSupport.StubHttpClient;
import com.qualificamaisanaliticinterface.api.ApiClient;
import com.qualificamaisanaliticinterface.features.courses.CourseService;
import com.qualificamaisanaliticinterface.features.courses.dto.CourseDto;
import com.qualificamaisanaliticinterface.features.registers.dto.SheetsPendingDto.ImportResult;
import com.qualificamaisanaliticinterface.session.UserSession;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static com.qualificamaisanaliticinterface.AuthTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

class SheetsPendingEditControllerTest {
    private static final String PATH = "/api/sheets/pending-registrations/45";
    private static final String INVALID = """
            {"id":45,"version":0,"status":"ERROR","row":7,"sourceTab":"Inscrições",
             "fields":{"cpf":"inválido","number":"doze","socialName":"Nome anterior","courseId":"#N/A",
                       "courseName":"Curso original","gender":"valor da planilha"},
             "errors":[{"field":"cpf","message":"CPF inválido"},{"field":"courseId","message":"Curso inválido"}]}
            """;

    @BeforeAll
    static void startJavaFx() {
        startFx();
    }

    @AfterEach
    void clearSession() {
        UserSession.clear();
    }

    @Test
    void savesOnlyChangedFieldsAndUsesVersionFromPartialCorrection() throws Exception {
        var http = new StubHttpClient();
        var editor = load(http);

        fx(() -> {
            assertEquals("inválido", editor.text("cpf").getText());
            assertEquals("doze", editor.text("number").getText());
            assertEquals("valor da planilha", ((ComboBox<?>) editor.form().lookup("#gender")).getValue());
            assertEquals("#N/A", editor.course().getValue().toString());
            assertFalse(editor.text("courseName").isEditable());
            assertEquals("CPF inválido", editor.error("cpf").getText());
            assertTrue(editor.error("courseId").isVisible());

            editor.text("cpf").setText("01234567890");
            editor.text("socialName").clear();
            editor.course().getSelectionModel().select(1);
            http.respond(200, """
                    {"status":"ERROR","pending":{"id":45,"version":1,"row":7,
                     "fields":{"cpf":"01234567890","number":"doze","courseId":"3","courseName":"Curso original"},
                     "errors":[{"field":"number","message":"Número inválido"}]},"result":null}
                    """);
            editor.save().fire();
            assertEquals(BASE_URL + PATH, http.lastRequest().uri().toString());
            assertEquals("PATCH", http.lastRequest().method());
            assertEquals(GSON.fromJson("""
                    {"version":0,"fields":{"cpf":"01234567890","socialName":"","courseId":"3"}}
                    """, JsonObject.class), payload(http));
            return null;
        });

        fx(() -> {
            assertFalse(editor.error("cpf").isVisible());
            assertTrue(editor.error("number").isVisible());
            assertEquals("Número inválido", editor.error("number").getText());
            editor.text("number").setText("12");
            http.respond(400, "{\"message\":\"Horários conflitantes.\"}");
            editor.save().fire();
            assertEquals(GSON.fromJson("""
                    {"version":1,"fields":{"number":"12"}}
                    """, JsonObject.class), payload(http));
            return null;
        });
        fx(() -> {
            assertEquals("12", editor.text("number").getText());
            assertEquals("Horários conflitantes.", editor.feedback().getText());
            return null;
        });
    }

    @Test
    void reloadsAfterConflictWithoutOverwritingDraftOrSendingOtherOperatorsChanges() throws Exception {
        var http = new StubHttpClient();
        var editor = load(http);
        fx(() -> {
            editor.text("cpf").setText("01234567890");
            http.respond(409, "{\"message\":\"Versão desatualizada.\"}");
            editor.save().fire();
            return null;
        });
        fx(() -> {
            assertTrue(editor.save().isDisabled());
            assertEquals("01234567890", editor.text("cpf").getText());
            http.respond(200, """
                    {"id":45,"version":5,"row":7,"fields":{"cpf":"inválido","number":"14"},"errors":[]}
                    """);
            editor.reload().fire();
            assertEquals("GET", http.lastRequest().method());
            return null;
        });
        fx(() -> {
            assertEquals("01234567890", editor.text("cpf").getText());
            assertEquals("14", editor.text("number").getText());
            http.respond(400, "{\"message\":\"Horários conflitantes.\"}");
            editor.save().fire();
            assertEquals(GSON.fromJson("""
                    {"version":5,"fields":{"cpf":"01234567890"}}
                    """, JsonObject.class), payload(http));
            return null;
        });
    }

    @Test
    void reportsImportedResultWhenRegistrationAlreadyExists() throws Exception {
        var http = new StubHttpClient();
        var imported = new AtomicReference<ImportResult>();
        var editor = load(http, imported::set);
        fx(() -> {
            editor.text("cpf").setText("01234567890");
            http.respond(200, """
                    {"status":"IMPORTED","pending":null,"result":{"inserted":0,"unchanged":1,
                     "conflicts":[],"errors":[],"ignoredRows":0}}
                    """);
            editor.save().fire();
            return null;
        });
        fx(() -> {
            assertNotNull(imported.get());
            assertEquals(0, imported.get().inserted());
            assertEquals(1, imported.get().unchanged());
            return null;
        });
    }

    private Editor load(StubHttpClient http) throws Exception {
        return load(http, result -> fail("A pendência deveria permanecer aberta."));
    }

    private Editor load(StubHttpClient http, Consumer<ImportResult> onImported) throws Exception {
        UserSession.start(session("test-token"));
        http.respond(200, INVALID);
        return fx(() -> {
            var loader = new FXMLLoader(getClass().getResource("/views/pages/registers/sheets-pending-edit.fxml"));
            var controller = new SheetsPendingEditController(new CourseService() {
                @Override
                public CompletableFuture<List<CourseDto>> findAll() {
                    return CompletableFuture.completedFuture(List.of(RegisterTestSupport.course()));
                }
            });
            loader.setControllerFactory(type -> controller);
            Parent pane = loader.load();
            new Stage().setScene(new Scene(pane));
            controller.open(new SheetsPendingService(new ApiClient(http, BASE_URL)), 45, () -> {}, onImported);
            var nodes = loader.getNamespace();
            return new Editor((GridPane) nodes.get("form"), (Button) nodes.get("saveButton"),
                    (Button) nodes.get("reloadButton"), (Label) nodes.get("feedback"));
        });
    }

    private JsonObject payload(StubHttpClient http) throws Exception {
        return GSON.fromJson(http.requestBody(), JsonObject.class);
    }

    private record Editor(GridPane form, Button save, Button reload, Label feedback) {
        TextField text(String field) { return (TextField) form.lookup("#" + field); }
        Label error(String field) { return (Label) form.lookup("#" + field + "Error"); }
        ComboBox<?> course() { return (ComboBox<?>) form.lookup("#courseId"); }
    }
}
