package br.com.telico.grade_service.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.grade_service.model.GradeHistory;

public interface GradeHistoryRepository extends JpaRepository<GradeHistory, Long> {
    List<GradeHistory> findByGradeIdOrderByChangedAtDescIdDesc(Long gradeId);
    List<GradeHistory> findByStudentIdOrderByChangedAtDescIdDesc(Long studentId);
}
