package br.com.telico.student_service.dto;

import jakarta.validation.constraints.NotBlank;

public record CsvImportRequest(
        @NotBlank(message = "CSV content is required")
        String csvContent,
        Boolean skipDuplicates
) {
    public boolean shouldSkipDuplicates() {
        return Boolean.TRUE.equals(skipDuplicates);
    }
}
