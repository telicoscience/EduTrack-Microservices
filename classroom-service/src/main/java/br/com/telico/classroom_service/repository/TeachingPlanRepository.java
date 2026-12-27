package br.com.telico.classroom_service.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import br.com.telico.classroom_service.model.TeachingPlan;

public interface TeachingPlanRepository extends JpaRepository<TeachingPlan, Long> {

    @Query("""
            SELECT p FROM TeachingPlan p
            JOIN FETCH p.subject s
            ORDER BY p.updatedAt DESC, p.id DESC
            """)
    List<TeachingPlan> findAllWithSubjectOrdered();
}
