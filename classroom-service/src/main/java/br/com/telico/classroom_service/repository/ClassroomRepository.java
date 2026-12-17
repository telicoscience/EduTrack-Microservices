package br.com.telico.classroom_service.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.telico.classroom_service.model.Classroom;
import jakarta.persistence.LockModeType;

public interface ClassroomRepository extends JpaRepository<Classroom, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Classroom c WHERE c.id = :id")
    Optional<Classroom> findByIdForUpdate(@Param("id") Long id);
}
