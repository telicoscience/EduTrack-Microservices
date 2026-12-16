package br.com.telico.student_service.guardian;

import br.com.telico.student_service.model.Student;
import jakarta.persistence.*;

@Entity
@Table(name = "guardian_links", uniqueConstraints = @UniqueConstraint(columnNames = {"guardian_id", "student_id"}))
public class GuardianLink {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "guardian_id", nullable = false)
    private Long guardianId;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student student;

    protected GuardianLink() {}

    GuardianLink(Long guardianId, Student student) {
        this.guardianId = guardianId;
        this.student = student;
    }
}
