package br.com.telico.grade_service.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.grade_service.model.IssuedSchoolDocument;

public interface IssuedSchoolDocumentRepository extends JpaRepository<IssuedSchoolDocument, Long> {
    Optional<IssuedSchoolDocument> findByVerificationCode(String verificationCode);
}
