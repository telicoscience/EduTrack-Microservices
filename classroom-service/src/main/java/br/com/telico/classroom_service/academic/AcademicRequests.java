package br.com.telico.classroom_service.academic;

import jakarta.validation.constraints.*;
import java.time.LocalDate;

public final class AcademicRequests {
    private AcademicRequests() {}

    public record CreateSubject(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 120) String name) {}

    public record CreatePeriod(
            @NotNull @Min(1) @Max(9999) Integer schoolYear,
            @NotBlank @Size(max = 80) String name,
            @NotNull LocalDate startsOn,
            @NotNull LocalDate endsOn) {}

    public record AssignTeacher(
            @NotNull @Positive Long teacherId,
            @NotNull @Positive Long subjectId,
            @NotNull @Positive Long periodId) {}
}
