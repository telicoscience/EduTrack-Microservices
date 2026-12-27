package br.com.telico.classroom_service.dto;

import java.time.LocalDate;

import br.com.telico.classroom_service.model.LessonJournalStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class LessonJournalRequest {

    @NotNull(message = "lessonDate is required")
    private LocalDate lessonDate;

    @NotNull(message = "teachingPeriods is required")
    @Min(value = 1, message = "teachingPeriods must be at least 1")
    @Max(value = 12, message = "teachingPeriods must be at most 12")
    private Integer teachingPeriods = 1;

    @NotBlank(message = "topic is required")
    @Size(max = 160, message = "topic must be at most 160 characters")
    private String topic;

    @NotBlank(message = "contentSummary is required")
    @Size(max = 2000, message = "contentSummary must be at most 2000 characters")
    private String contentSummary;

    @Size(max = 500, message = "methodology must be at most 500 characters")
    private String methodology;

    @Size(max = 500, message = "homework must be at most 500 characters")
    private String homework;

    @Size(max = 200, message = "bnccCodes must be at most 200 characters")
    private String bnccCodes;

    private LessonJournalStatus status = LessonJournalStatus.RECORDED;

    public LocalDate getLessonDate() {
        return lessonDate;
    }

    public void setLessonDate(LocalDate lessonDate) {
        this.lessonDate = lessonDate;
    }

    public Integer getTeachingPeriods() {
        return teachingPeriods;
    }

    public void setTeachingPeriods(Integer teachingPeriods) {
        this.teachingPeriods = teachingPeriods;
    }

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }

    public String getContentSummary() {
        return contentSummary;
    }

    public void setContentSummary(String contentSummary) {
        this.contentSummary = contentSummary;
    }

    public String getMethodology() {
        return methodology;
    }

    public void setMethodology(String methodology) {
        this.methodology = methodology;
    }

    public String getHomework() {
        return homework;
    }

    public void setHomework(String homework) {
        this.homework = homework;
    }

    public String getBnccCodes() {
        return bnccCodes;
    }

    public void setBnccCodes(String bnccCodes) {
        this.bnccCodes = bnccCodes;
    }

    public LessonJournalStatus getStatus() {
        return status;
    }

    public void setStatus(LessonJournalStatus status) {
        this.status = status;
    }
}
