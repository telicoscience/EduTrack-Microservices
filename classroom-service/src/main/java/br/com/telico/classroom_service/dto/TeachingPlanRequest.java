package br.com.telico.classroom_service.dto;

import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class TeachingPlanRequest {

    @NotNull(message = "subjectId is required")
    private Long subjectId;

    @NotBlank(message = "title is required")
    @Size(max = 160, message = "title must be at most 160 characters")
    private String title;

    @NotBlank(message = "gradeLevel is required")
    @Size(max = 60, message = "gradeLevel must be at most 60 characters")
    private String gradeLevel;

    @NotNull(message = "estimatedPeriods is required")
    @Min(value = 1, message = "estimatedPeriods must be at least 1")
    @Max(value = 12, message = "estimatedPeriods must be at most 12")
    private Integer estimatedPeriods = 2;

    @Size(max = 1000, message = "objectives must be at most 1000 characters")
    private String objectives;

    @NotBlank(message = "contentOutline is required")
    @Size(max = 2000, message = "contentOutline must be at most 2000 characters")
    private String contentOutline;

    @Size(max = 500, message = "methodology must be at most 500 characters")
    private String methodology;

    @Size(max = 500, message = "resources must be at most 500 characters")
    private String resources;

    @Size(max = 500, message = "homework must be at most 500 characters")
    private String homework;

    private List<String> bnccCodes;

    private boolean sharedWithSchool = false;

    public Long getSubjectId() {
        return subjectId;
    }

    public void setSubjectId(Long subjectId) {
        this.subjectId = subjectId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getGradeLevel() {
        return gradeLevel;
    }

    public void setGradeLevel(String gradeLevel) {
        this.gradeLevel = gradeLevel;
    }

    public Integer getEstimatedPeriods() {
        return estimatedPeriods;
    }

    public void setEstimatedPeriods(Integer estimatedPeriods) {
        this.estimatedPeriods = estimatedPeriods;
    }

    public String getObjectives() {
        return objectives;
    }

    public void setObjectives(String objectives) {
        this.objectives = objectives;
    }

    public String getContentOutline() {
        return contentOutline;
    }

    public void setContentOutline(String contentOutline) {
        this.contentOutline = contentOutline;
    }

    public String getMethodology() {
        return methodology;
    }

    public void setMethodology(String methodology) {
        this.methodology = methodology;
    }

    public String getResources() {
        return resources;
    }

    public void setResources(String resources) {
        this.resources = resources;
    }

    public String getHomework() {
        return homework;
    }

    public void setHomework(String homework) {
        this.homework = homework;
    }

    public List<String> getBnccCodes() {
        return bnccCodes;
    }

    public void setBnccCodes(List<String> bnccCodes) {
        this.bnccCodes = bnccCodes;
    }

    public boolean isSharedWithSchool() {
        return sharedWithSchool;
    }

    public void setSharedWithSchool(boolean sharedWithSchool) {
        this.sharedWithSchool = sharedWithSchool;
    }
}
