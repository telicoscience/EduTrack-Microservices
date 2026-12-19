package br.com.telico.activity_service.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.telico.activity_service.model.Activity;
import br.com.telico.activity_service.model.ActivityStatus;
import br.com.telico.activity_service.model.ActivityType;

public interface ActivityRepository extends JpaRepository<Activity, Long> {

    boolean existsByActiveActivityKey(String activeActivityKey);

    Optional<Activity> findByActiveActivityKey(String activeActivityKey);

    @Query("""
            SELECT a FROM Activity a
            WHERE (:classroomId IS NULL OR a.classroomId = :classroomId)
              AND (:subjectId IS NULL OR a.subjectId = :subjectId)
              AND (:academicPeriodId IS NULL OR a.academicPeriodId = :academicPeriodId)
              AND (:teachingAssignmentId IS NULL OR a.teachingAssignmentId = :teachingAssignmentId)
              AND (:type IS NULL OR a.type = :type)
              AND (:status IS NULL OR a.status = :status)
            ORDER BY a.dueDate ASC, a.id ASC
            """)
    List<Activity> findFiltered(
            @Param("classroomId") Long classroomId,
            @Param("subjectId") Long subjectId,
            @Param("academicPeriodId") Long academicPeriodId,
            @Param("teachingAssignmentId") Long teachingAssignmentId,
            @Param("type") ActivityType type,
            @Param("status") ActivityStatus status
    );
}
