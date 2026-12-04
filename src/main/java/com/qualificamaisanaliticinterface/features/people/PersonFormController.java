package com.qualificamaisanaliticinterface.features.people;

import com.qualificamaisanaliticinterface.api.ApiException;
import com.qualificamaisanaliticinterface.utils.FormValidation;
import com.google.gson.Gson;
import com.qualificamaisanaliticinterface.api.ApiClient;
import com.qualificamaisanaliticinterface.features.enuns.Disabilities;
import com.qualificamaisanaliticinterface.features.enuns.Education;
import com.qualificamaisanaliticinterface.features.enuns.Gender;
import com.qualificamaisanaliticinterface.features.enuns.WorkState;
import com.qualificamaisanaliticinterface.features.people.dto.PersonDto;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.controlsfx.control.CheckComboBox;
import org.controlsfx.control.SearchableComboBox;

import java.util.Set;
import java.util.concurrent.CompletionException;

public class PersonFormController {
    private final FormValidation validation = new FormValidation();

    @FXML
    public TextField nameField;
    @FXML
    public TextField socialNameField;
    @FXML
    public TextField cpfField;
    @FXML
    public TextField emailField;
    @FXML
    public TextField personalNumberField;
    @FXML
    public CheckBox hasWhatsAppCheckBox;
    @FXML
    public TextField familyNumberField;
    @FXML
    public ComboBox<Gender> genderField;
    @FXML
    public SearchableComboBox<Education> educationField;
    @FXML
    public SearchableComboBox<WorkState> workstateField;
    @FXML
    public CheckComboBox<Disabilities> disabilitiesField;
    @FXML
    public TextField numberField;
    @FXML
    public TextField streetField;
    @FXML
    public TextField neighborhoodField;
    @FXML
    public Label info;
    
    @FXML
    public DialogPane formDialogPane;
    public Button close;
    public Button add;
    private double dragOffsetX;
    private double dragOffsetY;

    private final ApiClient apiClient = new ApiClient();
    private final Gson gson = new Gson();
    private Runnable onAdded;


    @FXML
    private void initialize(){
        educationField.setOnShown(event -> {
            TextField search = (TextField) educationField.lookup(".combo-box-search");
            search.setPromptText("Pesquisar escolaridade...");
        });
        workstateField.setOnShown(event -> {
            TextField search = (TextField) workstateField.lookup(".combo-box-search");
            search.setPromptText("Pesquisar estado de trabalho...");
        });
        genderField.getItems().setAll(Gender.values());
        educationField.getItems().setAll(Education.values());
        workstateField.getItems().setAll(WorkState.values());
        disabilitiesField.getItems().setAll(Disabilities.values());

        disabilitiesField.skinProperty().addListener((obs, oldSkin, newSkin) -> {
            if(newSkin != null){
                ComboBox<?> internal = (ComboBox<?>) disabilitiesField.lookup("#disabilitiesField > .combo-box");
                internal.setVisibleRowCount(4);
            }
        });
    }

    @FXML
    private void onClickAddPerson(){
        info.setText("");
        validation.clear();
        validation.check(nameField, !nameField.getText().isBlank(), "Informe o nome completo.");
        validation.check(cpfField, cpfField.getText().strip().matches("[0-9]{11}|[0-9]{3}\\.[0-9]{3}\\.[0-9]{3}-[0-9]{2}"),
                "Informe um CPF com 11 dígitos.");
        validation.check(genderField, genderField.getValue() != null, "Selecione o gênero.");
        validation.check(educationField, educationField.getValue() != null, "Selecione a escolaridade.");
        validation.check(workstateField, workstateField.getValue() != null, "Selecione a situação de trabalho.");
        Integer number = validation.integer(numberField, 0, "Informe um número de endereço inteiro válido.");
        validation.check(streetField, !streetField.getText().isBlank(), "Informe a rua.");
        validation.check(neighborhoodField, !neighborhoodField.getText().isBlank(), "Informe o bairro.");
        String email = emailField.getText().strip();
        validation.check(emailField, PersonInput.isEmail(email),
                "Informe um e-mail válido.");
        validation.check(personalNumberField, PersonInput.isPhone(personalNumberField.getText()),
                "Informe o telefone pessoal com DDD.");
        String familyPhone = familyNumberField.getText();
        validation.check(familyNumberField, familyPhone.isBlank() || PersonInput.isPhone(familyPhone),
                "Informe um telefone válido com DDD.");
        Set<Disabilities> disabilities = Set.copyOf(disabilitiesField.getCheckModel().getCheckedItems());
        validation.check(disabilitiesField, PersonInput.isDisabilitySelectionValid(disabilities),
                "Selecione “Nenhuma” ou “Sem declaração” separadamente.");
        if (validation.hasErrors()) {
            validation.resize(formDialogPane);
            return;
        }

        addPerson(new PersonDto(nameField.getText(), socialNameField.getText(), cpfField.getText(),
                email, personalNumberField.getText(), hasWhatsAppCheckBox.isSelected(),
                familyPhone, new PersonDto.AddressDto(number,
                streetField.getText(), neighborhoodField.getText()), genderField.getValue(), educationField.getValue(),
                workstateField.getValue(), disabilities));
    }

    private void addPerson(PersonDto dto){
        formDialogPane.getContent().setDisable(true);
        apiClient.post("/api/person", gson.toJson(dto)).whenComplete((response, failure) -> {
            if(failure != null){
                Platform.runLater(() -> {
                    Throwable cause = failure;
                    while (cause instanceof CompletionException && cause.getCause() != null) {
                        cause = cause.getCause();
                    }
                    String message = cause.getMessage();

                    formDialogPane.getContent().setDisable(false);
                    if (cause instanceof ApiException apiError && apiError.isDuplicateRecord()) {
                        validation.check(cpfField, false, "Este CPF já está cadastrado.");
                        validation.resize(formDialogPane);
                        return;
                    }
                    info.setText(message == null ? "Não foi possível cadastrar a pessoa." : message);
                    if (info.getScene().getWindow() instanceof Stage stage) {
                        stage.sizeToScene();
                    }
                });
            }else{
                Platform.runLater(() -> {
                    formDialogPane.getContent().setDisable(false);
                    close.getScene().getWindow().hide();
                    if (onAdded != null) {
                        onAdded.run();
                    }
                });
            }
        });
    }

    @FXML
    private void onClickCancel() {
        close.getScene().getWindow().hide();
    }

    public void onDragPressed(MouseEvent mouseEvent) {
        Window window = formDialogPane.getScene().getWindow();
        dragOffsetX = mouseEvent.getScreenX() - window.getX();
        dragOffsetY = mouseEvent.getScreenY() - window.getY();
    }

    public void onDragMoved(MouseEvent mouseEvent) {
        Window window = formDialogPane.getScene().getWindow();
        window.setX(mouseEvent.getScreenX() - dragOffsetX);
        window.setY(mouseEvent.getScreenY() - dragOffsetY);
    }

    public void setOnAdded(Runnable onAdded){
        this.onAdded = onAdded;
    }
}
