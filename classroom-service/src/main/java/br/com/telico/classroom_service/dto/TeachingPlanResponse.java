package br.com.telico.classroom_service.dto;

import java.time.Instant;
import java.util.List;

public record TeachingPlanResponse(
        Long id,
        Long subjectId,
        String subjectCode,
        String subjectName,
        String title,
        String gradeLevel,
        Integer estimatedPeriods,
        String objectives,
        String contentOutline,
        String methodology,
        String resources,
        String homework,
        List<String> bnccCodes,
        List<BnccSkillResponse> bnccSkills,
        Long ownerTeacherId,
        boolean sharedWithSchool,
        boolean active,
        String createdByEmail,
        Instant createdAt,
        Instant updatedAt
) {
}
