package br.com.telico.student_service.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.telico.student_service.model.GuardianStudentRelationship;
import br.com.telico.student_service.model.RelationshipStatus;

public interface GuardianStudentRelationshipRepository extends JpaRepository<GuardianStudentRelationship, Long> {

    boolean existsByGuardianIdAndStudentIdAndStatus(
            Long guardianId,
            Long studentId,
            RelationshipStatus status
    );

    @Query("""
            SELECT r FROM GuardianStudentRelationship r
            JOIN FETCH r.student s
            JOIN FETCH r.guardian g
            WHERE (:guardianId IS NULL OR g.id = :guardianId)
              AND (:studentId IS NULL OR s.id = :studentId)
              AND (:status IS NULL OR r.status = :status)
            ORDER BY r.primaryGuardian DESC, r.id ASC
            """)
    List<GuardianStudentRelationship> findFiltered(
            @Param("guardianId") Long guardianId,
            @Param("studentId") Long studentId,
            @Param("status") RelationshipStatus status
    );
}
