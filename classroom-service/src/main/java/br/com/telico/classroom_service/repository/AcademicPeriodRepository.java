package br.com.telico.classroom_service.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;

public interface AcademicPeriodRepository extends JpaRepository<AcademicPeriod, Long> {
    Optional<AcademicPeriod> findByCodeIgnoreCase(String code);
    boolean existsByCodeIgnoreCase(String code);
    List<AcademicPeriod> findBySchoolYear(Integer schoolYear);
    List<AcademicPeriod> findByStatus(AcademicPeriodStatus status);
    List<AcademicPeriod> findBySchoolYearAndStatus(Integer schoolYear, AcademicPeriodStatus status);
}
