package br.com.telico.classroom_service.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.classroom_service.model.BnccSkill;

public interface BnccSkillRepository extends JpaRepository<BnccSkill, Long> {

    boolean existsByCodeIgnoreCase(String code);

    Optional<BnccSkill> findByCodeIgnoreCase(String code);

    List<BnccSkill> findAllByOrderByCodeAsc();
}
