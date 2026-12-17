package br.com.telico.classroom_service.dto;

import br.com.telico.classroom_service.model.Subject;

public record SubjectResponse(
        Long id,
        String code,
        String name,
        String description,
        Integer workloadHours,
        Boolean active
) {
    public static SubjectResponse from(Subject subject) {
        return new SubjectResponse(
                subject.getId(),
                subject.getCode(),
                subject.getName(),
                subject.getDescription(),
                subject.getWorkloadHours(),
                subject.getActive()
        );
    }
}
