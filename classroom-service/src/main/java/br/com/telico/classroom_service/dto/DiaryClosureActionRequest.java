package br.com.telico.classroom_service.dto;

import jakarta.validation.constraints.Size;

public class DiaryClosureActionRequest {

    @Size(max = 500, message = "notes must be at most 500 characters")
    private String notes;

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
