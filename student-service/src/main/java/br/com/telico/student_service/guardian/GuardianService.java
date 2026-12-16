package br.com.telico.student_service.guardian;

import br.com.telico.student_service.exception.StudentNotFoundException;
import br.com.telico.student_service.repository.StudentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GuardianService {
    public enum Action { READ_PUBLISHED_REPORT, READ_DRAFT, EDIT_GRADES, MANAGE_LINKS }

    private final GuardianLinkRepository links;
    private final StudentRepository students;

    public GuardianService(GuardianLinkRepository links, StudentRepository students) {
        this.links = links;
        this.students = students;
    }

    @Transactional
    public void link(Long guardianId, Long studentId) {
        var student = students.findById(studentId).orElseThrow(() -> new StudentNotFoundException(studentId));
        if (!links.existsByGuardianIdAndStudentId(guardianId, studentId)) {
            links.save(new GuardianLink(guardianId, student));
        }
    }

    @Transactional
    public void revoke(Long guardianId, Long studentId) {
        links.deleteByGuardianIdAndStudentId(guardianId, studentId);
    }

    // The caller must derive the guardian identity and role from a trusted principal.
    @Transactional(readOnly = true)
    public boolean allows(Long guardianId, Long studentId, Action action) {
        return action == Action.READ_PUBLISHED_REPORT && guardianId != null && studentId != null
                && links.existsByGuardianIdAndStudentId(guardianId, studentId);
    }
}
