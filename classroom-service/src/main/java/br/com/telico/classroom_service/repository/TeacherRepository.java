package br.com.telico.classroom_service.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.classroom_service.model.Teacher;

public interface TeacherRepository extends JpaRepository<Teacher, Long> {
    Optional<Teacher> findByEmployeeCodeIgnoreCase(String employeeCode);
    Optional<Teacher> findByEmailIgnoreCase(String email);
    Optional<Teacher> findByIdentityUserId(String identityUserId);
    boolean existsByEmployeeCodeIgnoreCase(String employeeCode);
    boolean existsByEmailIgnoreCase(String email);
    List<Teacher> findByActiveTrue();
}
