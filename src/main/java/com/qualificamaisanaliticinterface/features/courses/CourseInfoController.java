package com.qualificamaisanaliticinterface.features.courses;

import com.qualificamaisanaliticinterface.utils.FormValidation;
import com.qualificamaisanaliticinterface.features.courses.dto.CourseDto;
import com.qualificamaisanaliticinterface.features.registers.RegisterService;
import com.qualificamaisanaliticinterface.navigation.Navigator;
import com.qualificamaisanaliticinterface.utils.TextUtils;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.StringJoiner;

public class CourseInfoController {
    private final FormValidation validation = new FormValidation();
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);

    @FXML
    public DialogPane infoDialogPane;
    @FXML
    public Label name;
    @FXML
    public Label description;
    @FXML
    public Label start;
    @FXML
    public Label finish;
    @FXML
    public Label status;
    @FXML
    public Button close;
    @FXML
    private VBox documentsBox;
    @FXML
    private Button participantsButton;
    @FXML
    private CheckBox includeContact;
    @FXML
    private DatePicker reportStart;
    @FXML
    private DatePicker reportFinish;

    private CourseDto course;
    private double dragOffsetX;
    private double dragOffsetY;

    @FXML
    private void initialize() {
        FormValidation.configureDatePicker(reportStart);
        FormValidation.configureDatePicker(reportFinish);
    }

    public void setCourse(CourseDto course) {
        this.course = course;
        boolean invalidCourseId = course.id() == null || course.id() <= 0;
        documentsBox.setDisable(invalidCourseId);
        participantsButton.setDisable(invalidCourseId);
        name.setText(course.name());
        description.setText(course.description() == null
                ? "Não informado" : course.description());
        start.setText(course.start() == null ? "Não informada"
                : LocalDate.parse(course.start()).format(DATE_FORMAT));
        finish.setText(course.finish() == null ? "Não informada"
                : LocalDate.parse(course.finish()).format(DATE_FORMAT));
        status.setText(course.statusCourse() == null ? "Não informada" : course.statusCourse().toString());
    }

    @FXML
    private void onParticipantsClick() throws IOException {
        Navigator.openForm(infoDialogPane.getScene(), "/views/pages/courses/course-participants.fxml",
                (CourseParticipantsController controller) -> controller.setCourse(course));
    }

    @FXML
    private void onEnrollmentListClick() {
        downloadPdf("/courses/" + course.id() + "/enrollments?includeContact=" + includeContact.isSelected(),
                TextUtils.pdfFilename("Relação de inscritos", course.name()));
    }

    @FXML
    private void onScheduleClick() {
        downloadPeriodPdf("/courses/" + course.id() + "/schedule", "Cronograma do curso");
    }

    @FXML
    private void onAttendanceClick() {
        downloadPeriodPdf("/attendance?courseId=" + course.id(), "Relatório de frequência");
    }

    private void downloadPeriodPdf(String endpoint, String title) {
        validation.clear();
        LocalDate from = validation.date(reportStart, null);
        LocalDate to = validation.date(reportFinish, null);
        validation.check(reportFinish, from == null || to == null || !from.isAfter(to),
                "A data final deve ser igual ou posterior à inicial.", reportStart);
        if (validation.hasErrors()) {
            validation.resize(infoDialogPane);
            return;
        }

        StringJoiner parameters = new StringJoiner("&", endpoint.contains("?") ? "&" : "?", "")
                .setEmptyValue("");
        if (from != null) {
            parameters.add("start=" + from);
        }
        if (to != null) {
            parameters.add("finish=" + to);
        }
        downloadPdf(endpoint + parameters, TextUtils.pdfFilename(title, course.name()));
    }

    void downloadPdf(String endpoint, String filename) {
        new RegisterService().downloadPdf("/api/reports" + endpoint,
                filename, infoDialogPane.getScene().getWindow());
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
