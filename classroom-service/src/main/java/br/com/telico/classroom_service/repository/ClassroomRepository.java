package br.com.telico.classroom_service.repository;

import br.com.telico.classroom_service.model.Classroom;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface ClassroomRepository extends JpaRepository<Classroom, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Classroom> findForUpdateById(Long id);
}
