package br.com.telico.classroom_service.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;

public interface TeachingAssignmentRepository extends JpaRepository<TeachingAssignment, Long> {

    boolean existsByTeacherIdAndClassroomIdAndSubjectIdAndAcademicPeriodIdAndStatus(
            Long teacherId,
            Long classroomId,
            Long subjectId,
            Long academicPeriodId,
            TeachingAssignmentStatus status
    );

    @Query("""
            SELECT ta FROM TeachingAssignment ta
            JOIN FETCH ta.teacher t
            JOIN FETCH ta.classroom c
            JOIN FETCH ta.subject s
            JOIN FETCH ta.academicPeriod ap
            WHERE (:teacherId IS NULL OR t.id = :teacherId)
              AND (:classroomId IS NULL OR c.id = :classroomId)
              AND (:subjectId IS NULL OR s.id = :subjectId)
              AND (:academicPeriodId IS NULL OR ap.id = :academicPeriodId)
              AND (:status IS NULL OR ta.status = :status)
            """)
    List<TeachingAssignment> findFiltered(
            @Param("teacherId") Long teacherId,
            @Param("classroomId") Long classroomId,
            @Param("subjectId") Long subjectId,
            @Param("academicPeriodId") Long academicPeriodId,
            @Param("status") TeachingAssignmentStatus status
    );
    @Query("""
            SELECT COUNT(ta) > 0 FROM TeachingAssignment ta
            WHERE ta.academicPeriod.id = :periodId
              AND ta.status = :status
              AND (ta.startDate < :startDate OR ta.endDate > :endDate)
            """)
    boolean existsActiveOutsideDateRange(
            @Param("periodId") Long periodId,
            @Param("status") TeachingAssignmentStatus status,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );
}
