package br.com.telico.classroom_service.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.telico.classroom_service.model.Enrollment;
import br.com.telico.classroom_service.model.EnrollmentStatus;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    boolean existsByStudentIdAndAcademicPeriodIdAndStatus(
            Long studentId,
            Long academicPeriodId,
            EnrollmentStatus status
    );

    long countByClassroomIdAndAcademicPeriodIdAndStatus(
            Long classroomId,
            Long academicPeriodId,
            EnrollmentStatus status
    );

    @Query("""
            SELECT e FROM Enrollment e
            JOIN FETCH e.classroom c
            JOIN FETCH e.academicPeriod ap
            WHERE (:studentId IS NULL OR e.studentId = :studentId)
              AND (:classroomId IS NULL OR c.id = :classroomId)
              AND (:academicPeriodId IS NULL OR ap.id = :academicPeriodId)
              AND (:status IS NULL OR e.status = :status)
            ORDER BY ap.schoolYear DESC, e.enrollmentDate DESC, e.id DESC
            """)
    List<Enrollment> findFiltered(
            @Param("studentId") Long studentId,
            @Param("classroomId") Long classroomId,
            @Param("academicPeriodId") Long academicPeriodId,
            @Param("status") EnrollmentStatus status
    );
}
