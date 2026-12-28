package br.com.telico.classroom_service.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;

import br.com.telico.classroom_service.model.SchoolCalendarEventType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class CalendarEventRequest {

    @NotNull(message = "academicPeriodId is required")
    private Long academicPeriodId;

    private Long classroomId;

    @Size(max = 64, message = "schoolCode must be at most 64 characters")
    private String schoolCode;

    @NotNull(message = "eventDate is required")
    private LocalDate eventDate;

    @NotNull(message = "eventType is required")
    private SchoolCalendarEventType eventType;

    @NotBlank(message = "title is required")
    @Size(max = 140, message = "title must be at most 140 characters")
    private String title;

    @Size(max = 500, message = "description must be at most 500 characters")
    private String description;

    @NotNull(message = "teachingPeriods is required")
    @Min(value = 0, message = "teachingPeriods must be zero or positive")
    @Max(value = 12, message = "teachingPeriods must be at most 12")
    private Integer teachingPeriods;

    private DayOfWeek referenceWeekday;

    private LocalDate replacesDate;

    public Long getAcademicPeriodId() {
        return academicPeriodId;
    }

    public void setAcademicPeriodId(Long academicPeriodId) {
        this.academicPeriodId = academicPeriodId;
    }

    public Long getClassroomId() {
        return classroomId;
    }

    public void setClassroomId(Long classroomId) {
        this.classroomId = classroomId;
    }

    public String getSchoolCode() {
        return schoolCode;
    }

    public void setSchoolCode(String schoolCode) {
        this.schoolCode = schoolCode;
    }

    public LocalDate getEventDate() {
        return eventDate;
    }

    public void setEventDate(LocalDate eventDate) {
        this.eventDate = eventDate;
    }

    public SchoolCalendarEventType getEventType() {
        return eventType;
    }

    public void setEventType(SchoolCalendarEventType eventType) {
        this.eventType = eventType;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getTeachingPeriods() {
        return teachingPeriods;
    }

    public void setTeachingPeriods(Integer teachingPeriods) {
        this.teachingPeriods = teachingPeriods;
    }

    public DayOfWeek getReferenceWeekday() {
        return referenceWeekday;
    }

    public void setReferenceWeekday(DayOfWeek referenceWeekday) {
        this.referenceWeekday = referenceWeekday;
    }

    public LocalDate getReplacesDate() {
        return replacesDate;
    }

    public void setReplacesDate(LocalDate replacesDate) {
        this.replacesDate = replacesDate;
    }
}
