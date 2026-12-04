package com.qualificamaisanaliticinterface.utils;

import javafx.beans.Observable;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import org.controlsfx.control.CheckComboBox;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class FormValidation {
    private static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm")
            .withResolverStyle(ResolverStyle.STRICT);

    private record FieldMessage(Label label, Set<Node> relatedFields) {}

    private final Map<Node, FieldMessage> messages = new LinkedHashMap<>();

    public static void configureDatePicker(DatePicker field) {
        TextUtils.configureDatePicker(field);
        StringConverter<LocalDate> formatter = field.getConverter();
        field.setConverter(new StringConverter<>() {
            @Override
            public String toString(LocalDate value) {
                return formatter.toString(value);
            }

            @Override
            public LocalDate fromString(String text) {
                try {
                    return TextUtils.parseDateInput(text);
                } catch (DateTimeParseException invalidDate) {
                    // Keep the typed text available for validation after the field loses focus.
                    return field.getValue();
                }
            }
        });
        field.addEventFilter(KeyEvent.KEY_RELEASED, event -> {
            if (event.getCode() == KeyCode.ENTER) {
                try {
                    TextUtils.parseDateInput(field.getEditor().getText());
                } catch (DateTimeParseException invalidDate) {
                    event.consume();
                }
            }
        });
    }


    public void clear() {
        messages.forEach((field, error) -> display(field, error.label(), ""));
    }

    public void check(Node field, boolean valid, String message, Node... relatedFields) {
        if (!valid) {
            FieldMessage error = messages.computeIfAbsent(field,
                    node -> new FieldMessage(createLabel(node), new HashSet<>()));
            for (Node related : relatedFields) {
                if (error.relatedFields().add(related)) {
                    watch(related, () -> display(field, error.label(), ""));
                }
            }
            display(field, error.label(), message);
        }
    }

    public boolean hasErrors() {
        return messages.values().stream().anyMatch(error -> error.label().isVisible());
    }

    public void resize(Node node) {
        if (node.getScene() != null && node.getScene().getWindow() instanceof Stage stage && stage.isShowing()) {
            stage.sizeToScene();
        }
    }

    public LocalDate date(DatePicker field, String requiredMessage) {
        try {
            LocalDate date = TextUtils.parseDateInput(field.getEditor().getText());
            check(field, date != null || requiredMessage == null, requiredMessage);
            return date;
        } catch (DateTimeParseException invalidDate) {
            check(field, false, "Informe uma data válida no formato dd/mm/aaaa.");
            return null;
        }
    }

    public LocalTime time(TextField field) {
        try {
            return LocalTime.parse(field.getText(), TIME);
        } catch (DateTimeParseException invalidTime) {
            check(field, false, "Informe um horário válido no formato HH:mm.");
            return null;
        }
    }

    public Integer integer(TextField field, int minimum, String message) {
        try {
            int number = Integer.parseInt(field.getText().strip());
            check(field, number >= minimum, message);
            return number >= minimum ? number : null;
        } catch (NumberFormatException invalidNumber) {
            check(field, false, message);
            return null;
        }
    }

    private Label createLabel(Node field) {
        Node anchor = anchor(field);
        VBox column = (VBox) anchor.getParent();
        if (anchor instanceof StackPane) {
            anchor.getStyleClass().add("password-input");
        }
        Label label = new Label();
        label.setId(field.getId() + "Error");
        label.setLabelFor(field);
        label.getStyleClass().add("field-error");
        label.setWrapText(true);
        label.setMinWidth(0);
        label.setPrefWidth(0);
        label.setMaxWidth(Double.MAX_VALUE);
        label.setMinHeight(Region.USE_PREF_SIZE);
        label.managedProperty().bind(label.visibleProperty());
        label.setVisible(false);
        column.getChildren().add(column.getChildren().indexOf(anchor) + 1, label);

        watch(field, () -> display(field, label, ""));
        return label;
    }

    private static Node anchor(Node field) {
        return field.getParent() instanceof StackPane ? field.getParent() : field;
    }

    private static void display(Node field, Label label, String message) {
        boolean invalid = !message.isEmpty();
        label.setText(message);
        label.setVisible(invalid);
        field.pseudoClassStateChanged(INVALID, invalid);
        if (anchor(field) != field) {
            anchor(field).pseudoClassStateChanged(INVALID, invalid);
        }
    }

    private static void watch(Node field, Runnable clear) {
        if (field instanceof DatePicker date) {
            watch(date.getEditor().textProperty(), clear);
        } else if (field instanceof TextInputControl text) {
            watch(text.textProperty(), clear);
        } else if (field instanceof ComboBoxBase<?> combo) {
            watch(combo.valueProperty(), clear);
        } else if (field instanceof ToggleButton toggle) {
            watch(toggle.selectedProperty(), clear);
        } else if (field instanceof CheckComboBox<?> combo) {
            watch(combo.getCheckModel().getCheckedItems(), clear);
        }
    }

    private static void watch(Observable value, Runnable clear) {
        value.addListener(observable -> clear.run());
    }
}
