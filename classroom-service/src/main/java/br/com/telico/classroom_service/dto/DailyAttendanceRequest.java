package br.com.telico.classroom_service.dto;

import java.time.LocalDate;
import java.util.List;

import br.com.telico.classroom_service.model.AttendanceStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class DailyAttendanceRequest {

    @NotNull(message = "attendanceDate is required")
    private LocalDate attendanceDate;

    @NotNull(message = "teachingPeriods is required")
    @Min(value = 1, message = "teachingPeriods must be at least 1")
    @Max(value = 12, message = "teachingPeriods must be at most 12")
    private Integer teachingPeriods = 1;

    @Size(max = 500, message = "notes must be at most 500 characters")
    private String notes;

    @Valid
    @NotEmpty(message = "entries must contain at least one enrolled student")
    private List<StudentAttendanceEntry> entries;

    public static class StudentAttendanceEntry {
        @NotNull(message = "studentId is required")
        private Long studentId;

        @NotNull(message = "status is required")
        private AttendanceStatus status;

        @Size(max = 300, message = "justification must be at most 300 characters")
        private String justification;

        public Long getStudentId() {
            return studentId;
        }

        public void setStudentId(Long studentId) {
            this.studentId = studentId;
        }

        public AttendanceStatus getStatus() {
            return status;
        }

        public void setStatus(AttendanceStatus status) {
            this.status = status;
        }

        public String getJustification() {
            return justification;
        }

        public void setJustification(String justification) {
            this.justification = justification;
        }
    }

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

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public List<StudentAttendanceEntry> getEntries() {
        return entries;
    }

    public void setEntries(List<StudentAttendanceEntry> entries) {
        this.entries = entries;
    }
}
