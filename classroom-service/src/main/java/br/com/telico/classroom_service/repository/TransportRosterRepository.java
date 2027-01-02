package br.com.telico.classroom_service.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.classroom_service.model.TransportRoster;

public interface TransportRosterRepository extends JpaRepository<TransportRoster, Long> {
    Optional<TransportRoster> findByStudentIdAndRouteCode(Long studentId, String routeCode);
    List<TransportRoster> findByActiveTrue();
}
