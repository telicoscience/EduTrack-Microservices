package br.com.telico.grade_service.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.telico.grade_service.model.Grade;
import br.com.telico.grade_service.model.GradeStatus;

public interface GradeRepository extends JpaRepository<Grade, Long> {

    boolean existsByStudentIdAndActivityId(Long studentId, Long activityId);

    Optional<Grade> findByStudentIdAndActivityId(Long studentId, Long activityId);

    Optional<Grade> findByIdempotencyKey(String idempotencyKey);

    @Query("""
            SELECT g FROM Grade g
            WHERE (:studentId IS NULL OR g.studentId = :studentId)
              AND (:activityId IS NULL OR g.activityId = :activityId)
              AND (:classroomId IS NULL OR g.classroomId = :classroomId)
              AND (:subjectId IS NULL OR g.subjectId = :subjectId)
              AND (:academicPeriodId IS NULL OR g.academicPeriodId = :academicPeriodId)
              AND (:status IS NULL OR g.status = :status)
            ORDER BY g.academicPeriodId ASC, g.subjectId ASC, g.activityId ASC
            """)
    List<Grade> findFiltered(
            @Param("studentId") Long studentId,
            @Param("activityId") Long activityId,
            @Param("classroomId") Long classroomId,
            @Param("subjectId") Long subjectId,
            @Param("academicPeriodId") Long academicPeriodId,
            @Param("status") GradeStatus status
    );
}
