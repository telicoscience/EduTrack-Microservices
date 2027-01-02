package br.com.telico.grade_service.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.grade_service.model.BnccDiagnosticOutcome;

public interface BnccDiagnosticOutcomeRepository extends JpaRepository<BnccDiagnosticOutcome, Long> {
    List<BnccDiagnosticOutcome> findByClassroomIdOrderByBnccSkillCodeAscIdAsc(Long classroomId);
    List<BnccDiagnosticOutcome> findByStudentIdOrderByBnccSkillCodeAscIdAsc(Long studentId);
}
