package br.com.telico.student_service.guardian;

import org.springframework.data.jpa.repository.JpaRepository;

interface GuardianLinkRepository extends JpaRepository<GuardianLink, Long> {
    boolean existsByGuardianIdAndStudentId(Long guardianId, Long studentId);
    long deleteByGuardianIdAndStudentId(Long guardianId, Long studentId);
}
