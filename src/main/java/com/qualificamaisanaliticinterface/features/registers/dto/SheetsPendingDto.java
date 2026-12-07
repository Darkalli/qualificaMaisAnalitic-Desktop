package com.qualificamaisanaliticinterface.features.registers.dto;

import java.util.List;
import java.util.Map;

public final class SheetsPendingDto {
    private SheetsPendingDto() {}

    public record Summary(long id, String status, long version, String spreadsheetId, String sourceTab,
                          int row, String fullName, String courseName, List<FieldError> errors) {}

    public record Detail(long id, String status, long version, String spreadsheetId, String sourceTab,
                         int row, Map<String, String> fields, List<FieldError> errors) {}

    public record FieldError(String field, String message) {}

    public record Change(long version, Map<String, String> fields) {}

    public record Correction(Status status, Detail pending, ImportResult result) {}

    public enum Status { ERROR, IMPORTED }

    public record ImportResult(int inserted, int unchanged, List<Conflict> conflicts,
                               List<RowError> errors, int ignoredRows) {}

    public record Conflict(long registerId, List<String> fields) {}

    public record RowError(int row, String message) {}
}
