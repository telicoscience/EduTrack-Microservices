package br.com.telico.classroom_service.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.classroom_service.model.PreEnrollmentRequest;

public interface PreEnrollmentRequestRepository extends JpaRepository<PreEnrollmentRequest, Long> {
    Optional<PreEnrollmentRequest> findByProtocolCode(String protocolCode);

    List<PreEnrollmentRequest> findByPreferredSchoolCodeAndDesiredGradeAndAcademicPeriodIdAndStatusOrderByCreatedAtAscIdAsc(
            String preferredSchoolCode,
            String desiredGrade,
            Long academicPeriodId,
            String status
    );
}
