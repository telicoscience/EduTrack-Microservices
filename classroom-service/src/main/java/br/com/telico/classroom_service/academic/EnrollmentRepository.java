package br.com.telico.classroom_service.academic;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {
    long countByClassroomIdAndEndedOnIsNull(Long classroomId);
    boolean existsByClassroomId(Long classroomId);
    boolean existsByStudentIdAndEndedOnIsNull(Long studentId);
    Optional<Enrollment> findFirstByClassroomIdAndStudentIdOrderByIdDesc(Long classroomId, Long studentId);
    List<Enrollment> findByClassroomIdOrderById(Long classroomId);
    List<Enrollment> findByClassroomIdAndEndedOnIsNullOrderById(Long classroomId);
}
