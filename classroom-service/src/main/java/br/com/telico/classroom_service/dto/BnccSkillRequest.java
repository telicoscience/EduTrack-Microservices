package br.com.telico.classroom_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class BnccSkillRequest {

    @NotBlank(message = "code is required")
    @Size(max = 32, message = "code must be at most 32 characters")
    private String code;

    @NotBlank(message = "knowledgeArea is required")
    @Size(max = 80, message = "knowledgeArea must be at most 80 characters")
    private String knowledgeArea;

    @Size(max = 32, message = "subjectCode must be at most 32 characters")
    private String subjectCode;

    @NotBlank(message = "gradeLevel is required")
    @Size(max = 60, message = "gradeLevel must be at most 60 characters")
    private String gradeLevel;

    @NotBlank(message = "description is required")
    @Size(max = 800, message = "description must be at most 800 characters")
    private String description;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getKnowledgeArea() {
        return knowledgeArea;
    }

    public void setKnowledgeArea(String knowledgeArea) {
        this.knowledgeArea = knowledgeArea;
    }

    public String getSubjectCode() {
        return subjectCode;
    }

    public void setSubjectCode(String subjectCode) {
        this.subjectCode = subjectCode;
    }

    public String getGradeLevel() {
        return gradeLevel;
    }

    public void setGradeLevel(String gradeLevel) {
        this.gradeLevel = gradeLevel;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
