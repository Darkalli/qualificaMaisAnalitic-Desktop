package com.qualificamaisanaliticinterface.features.classes;

import com.qualificamaisanaliticinterface.features.classes.dto.ClassDto;
import com.qualificamaisanaliticinterface.utils.TextUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.Objects;

record ClassSchedule(LocalDateTime start, LocalDateTime end) {
    static LocalDate dateOf(ClassDto lesson) {
        if (lesson.day() == null) {
            return null;
        }
        try {
            return TextUtils.parseDateOrDateTime(lesson.day()).toLocalDate();
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    static ClassSchedule of(ClassDto lesson) {
        LocalDate date = dateOf(lesson);
        if (date == null || lesson.start() == null || lesson.finish() == null) {
            return null;
        }
        try {
            return of(date, LocalTime.parse(lesson.start()), LocalTime.parse(lesson.finish()));
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    static ClassSchedule of(LocalDate date, LocalTime start, LocalTime end) {
        LocalDateTime finish = date.atTime(end);
        return new ClassSchedule(date.atTime(start), end.isBefore(start) ? finish.plusDays(1) : finish);
    }

    boolean overlaps(ClassSchedule other) {
        return start.isBefore(other.end) && end.isAfter(other.start);
    }

    boolean matches(ClassDto lesson, Long courseId) {
        return lesson.course() != null && Objects.equals(courseId, lesson.course().id()) && equals(of(lesson));
    }
}
