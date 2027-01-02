package br.com.telico.classroom_service.dto;

import br.com.telico.classroom_service.model.EducationModality;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public class CreateClassroomRequest {
    @NotBlank
    private String name;
    private String grade;
    private Integer schoolYear;
    private String shift;
    @Positive(message = "capacity must be positive")
    private Integer capacity;
    private String schoolCode;
    private EducationModality educationModality;
    private String ejaStageSegment;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getGrade() {
        return grade;
    }

    public void setGrade(String grade) {
        this.grade = grade;
    }

    public Integer getSchoolYear() {
        return schoolYear;
    }

    public void setSchoolYear(Integer schoolYear) {
        this.schoolYear = schoolYear;
    }

    public String getShift() {
        return shift;
    }

    public void setShift(String shift) {
        this.shift = shift;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public void setCapacity(Integer capacity) {
        this.capacity = capacity;
    }

    public String getSchoolCode() {
        return schoolCode;
    }

    public void setSchoolCode(String schoolCode) {
        this.schoolCode = schoolCode;
    }

    public EducationModality getEducationModality() {
        return educationModality;
    }

    public void setEducationModality(EducationModality educationModality) {
        this.educationModality = educationModality;
    }

    public String getEjaStageSegment() {
        return ejaStageSegment;
    }

    public void setEjaStageSegment(String ejaStageSegment) {
        this.ejaStageSegment = ejaStageSegment;
    }
}
