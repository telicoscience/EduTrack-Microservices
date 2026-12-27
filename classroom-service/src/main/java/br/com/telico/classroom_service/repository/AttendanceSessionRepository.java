package br.com.telico.classroom_service.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.telico.classroom_service.model.AttendanceSession;

public interface AttendanceSessionRepository extends JpaRepository<AttendanceSession, Long> {

    Optional<AttendanceSession> findByTeachingAssignmentIdAndAttendanceDate(Long assignmentId, LocalDate attendanceDate);

    @Query("""
            SELECT DISTINCT s FROM AttendanceSession s
            LEFT JOIN FETCH s.records r
            JOIN FETCH s.teachingAssignment ta
            JOIN FETCH ta.classroom c
            JOIN FETCH ta.subject subj
            JOIN FETCH ta.academicPeriod ap
            WHERE ta.id = :assignmentId
            ORDER BY s.attendanceDate ASC, s.id ASC
            """)
    List<AttendanceSession> findByAssignmentWithRecords(@Param("assignmentId") Long assignmentId);

    @Query("""
            SELECT DISTINCT s FROM AttendanceSession s
            JOIN FETCH s.records r
            JOIN FETCH s.teachingAssignment ta
            JOIN FETCH ta.classroom c
            JOIN FETCH ta.subject subj
            JOIN FETCH ta.academicPeriod ap
            WHERE r.studentId = :studentId
              AND (:academicPeriodId IS NULL OR ap.id = :academicPeriodId)
            ORDER BY s.attendanceDate ASC, s.id ASC
            """)
    List<AttendanceSession> findByStudentIdWithRecords(
            @Param("studentId") Long studentId,
            @Param("academicPeriodId") Long academicPeriodId
    );
}
