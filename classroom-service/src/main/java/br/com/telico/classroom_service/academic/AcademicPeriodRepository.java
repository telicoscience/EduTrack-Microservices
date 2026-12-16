package br.com.telico.classroom_service.academic;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface AcademicPeriodRepository extends JpaRepository<AcademicPeriod, Long> {
    List<AcademicPeriod> findBySchoolYearOrderByStartsOn(int schoolYear);
}
