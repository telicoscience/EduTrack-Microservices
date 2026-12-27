package br.com.telico.classroom_service.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.classroom_service.model.ClassDiaryClosure;

public interface ClassDiaryClosureRepository extends JpaRepository<ClassDiaryClosure, Long> {

    Optional<ClassDiaryClosure> findByTeachingAssignmentId(Long teachingAssignmentId);
}
