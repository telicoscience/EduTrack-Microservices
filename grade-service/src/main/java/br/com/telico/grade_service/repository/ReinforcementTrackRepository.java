package br.com.telico.grade_service.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.grade_service.model.ReinforcementTrack;

public interface ReinforcementTrackRepository extends JpaRepository<ReinforcementTrack, Long> {
    List<ReinforcementTrack> findByStudentIdOrderByAssignedAtDescIdDesc(Long studentId);
}
