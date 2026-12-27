package br.com.telico.classroom_service.dto;

public record BnccSkillResponse(
        Long id,
        String code,
        String knowledgeArea,
        String subjectCode,
        String gradeLevel,
        String description,
        boolean active
) {
}
