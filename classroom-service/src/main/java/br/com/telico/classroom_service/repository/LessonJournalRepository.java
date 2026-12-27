package br.com.telico.classroom_service.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.telico.classroom_service.model.LessonJournalEntry;

public interface LessonJournalRepository extends JpaRepository<LessonJournalEntry, Long> {

    boolean existsByActiveScopeKey(String activeScopeKey);

    @Query("""
            SELECT e FROM LessonJournalEntry e
            JOIN FETCH e.teachingAssignment ta
            JOIN FETCH ta.classroom c
            JOIN FETCH ta.subject s
            JOIN FETCH ta.academicPeriod ap
            WHERE ta.id = :assignmentId
            ORDER BY e.lessonDate ASC, e.id ASC
            """)
    List<LessonJournalEntry> findByAssignmentOrdered(@Param("assignmentId") Long assignmentId);
}
