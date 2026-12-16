package br.com.telico.classroom_service.academic;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeachingAssignmentRepository extends JpaRepository<TeachingAssignment, Long> {
    List<TeachingAssignment> findByClassroomIdOrderById(Long classroomId);
    boolean existsByClassroomId(Long classroomId);
}
