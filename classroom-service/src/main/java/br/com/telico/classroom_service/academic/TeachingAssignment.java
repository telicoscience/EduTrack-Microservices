package br.com.telico.classroom_service.academic;

import br.com.telico.classroom_service.model.Classroom;
import jakarta.persistence.*;

@Entity
@Table(name = "teaching_assignments", uniqueConstraints = @UniqueConstraint(
        columnNames = {"classroom_id", "subject_id", "period_id", "teacher_id"}))
public class TeachingAssignment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id")
    private Classroom classroom;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "subject_id")
    private Subject subject;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "period_id")
    private AcademicPeriod period;
    @Column(name = "teacher_id", nullable = false)
    private Long teacherId;

    protected TeachingAssignment() {}

    TeachingAssignment(Classroom classroom, Subject subject, AcademicPeriod period, Long teacherId) {
        this.classroom = classroom;
        this.subject = subject;
        this.period = period;
        this.teacherId = teacherId;
    }

    public record View(Long id, Long classroomId, Long teacherId, Long subjectId, Long periodId) {}

    View view() {
        return new View(id, classroom.getId(), teacherId, subject.getId(), period.getId());
    }
}
