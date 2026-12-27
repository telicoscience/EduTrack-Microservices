package br.com.telico.classroom_service.dto;

import java.time.LocalDate;

import br.com.telico.classroom_service.model.AttendanceStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class BulkDayAttendanceRequest {

    @NotNull(message = "attendanceDate is required")
    private LocalDate attendanceDate;

    @NotNull(message = "teachingPeriods is required")
    @Min(value = 1, message = "teachingPeriods must be at least 1")
    @Max(value = 12, message = "teachingPeriods must be at most 12")
    private Integer teachingPeriods = 1;

    @NotNull(message = "defaultStatus is required")
    private AttendanceStatus defaultStatus = AttendanceStatus.PRESENT;

    @Size(max = 500, message = "notes must be at most 500 characters")
    private String notes;

    public LocalDate getAttendanceDate() {
        return attendanceDate;
    }

    public void setAttendanceDate(LocalDate attendanceDate) {
        this.attendanceDate = attendanceDate;
    }

    public Integer getTeachingPeriods() {
        return teachingPeriods;
    }

    public void setTeachingPeriods(Integer teachingPeriods) {
        this.teachingPeriods = teachingPeriods;
    }

    public AttendanceStatus getDefaultStatus() {
        return defaultStatus;
    }

    public void setDefaultStatus(AttendanceStatus defaultStatus) {
        this.defaultStatus = defaultStatus;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
