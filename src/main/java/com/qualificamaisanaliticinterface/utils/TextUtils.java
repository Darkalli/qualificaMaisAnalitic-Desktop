package com.qualificamaisanaliticinterface.utils;

import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.util.converter.LocalDateStringConverter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.function.Consumer;

public class  TextUtils {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter DATE_INPUT_FORMAT = DateTimeFormatter.ofPattern("d/M/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);

    public static void configureDatePicker(DatePicker datePicker) {
        datePicker.setConverter(new LocalDateStringConverter(DATE_FORMAT, DATE_INPUT_FORMAT));
    }

    static LocalDate parseDateInput(String text) {
        return text == null || text.isBlank() ? null : LocalDate.parse(text.strip(), DATE_INPUT_FORMAT);
    }

    public static <T> void configureEmptyText(
            ComboBox<T> combo,
            String emptyText
    ) {
        combo.setButtonCell(new ListCell<T>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);

                setText(item == null ? emptyText : item.toString());
                setGraphic(null);
            }
        });
        combo.setPromptText(emptyText);
    }
    public static String formatDate(String date) {
        if (date == null) return "";
        try {
            return LocalDate.parse(date).format(DATE_FORMAT);
        } catch (DateTimeParseException invalidDate) {
            return date;
        }
    }

    public static String formatDateOrDateTime(String date) {
        return formatDateOrDateTime(date, date == null ? "" : date);
    }

    public static String formatDateOrDateTime(String date, String fallback) {
        if (date == null) {
            return fallback;
        }
        try {
            return parseDateOrDateTime(date).format(date.contains("T") ? DATE_TIME_FORMAT : DATE_FORMAT);
        } catch (DateTimeParseException invalidDate) {
            return fallback;
        }
    }

    public static LocalDateTime parseDateOrDateTime(String date) {
        if (date.contains("T")) {
            return LocalDateTime.parse(date, DateTimeFormatter.ISO_DATE_TIME);
        }
        return LocalDate.parse(date).atStartOfDay();
    }

    public static String pdfFilename(String title, String name) {
        String safeName = name == null ? "" : name.replaceAll("[<>:\"/\\\\|?*\\p{Cntrl}]+", " ")
                .replaceAll(" +", " ")
                .strip()
                .replaceAll("[. ]+$", "");
        return safeName.isEmpty() ? title + ".pdf" : title + " - " + safeName + ".pdf";
    }

    public static <T> void configureCopy(TableView<T> table){
        configureCopy(table, text -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(text);
            Clipboard.getSystemClipboard().setContent(content);
        });
    }

    static <T> void configureCopy(TableView<T> table, Consumer<String> copy){
        table.getSelectionModel().setCellSelectionEnabled(true);
        table.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (!event.isShortcutDown() || event.getCode() != KeyCode.C){
                return;
            }

            var selectedCells = table.getSelectionModel().getSelectedCells();

            if (selectedCells.isEmpty()){
                return;
            }
            TablePosition position = selectedCells.getFirst();
            TableColumn column = position.getTableColumn();

            if(column == null){
                return;
            }

            Object value = column.getCellData(position.getRow());

            if (value == null){
                return;
            }

            copy.accept(value.toString());
            event.consume();
        });
    }
}
