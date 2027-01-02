package br.com.telico.classroom_service.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.classroom_service.model.EarlyChildhoodDescriptiveReport;

public interface EarlyChildhoodDescriptiveReportRepository extends JpaRepository<EarlyChildhoodDescriptiveReport, Long> {
    List<EarlyChildhoodDescriptiveReport> findByStudentIdOrderByAcademicPeriodIdAscIdAsc(Long studentId);
    List<EarlyChildhoodDescriptiveReport> findByStudentIdAndStatusOrderByAcademicPeriodIdAscIdAsc(Long studentId, String status);
}
