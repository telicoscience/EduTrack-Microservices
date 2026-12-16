package br.com.telico.classroom_service.academic;

import br.com.telico.classroom_service.model.Classroom;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "enrollments", indexes = {
    @Index(columnList = "classroom_id, ended_on"),
    @Index(columnList = "student_id, ended_on")
})
public class Enrollment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id")
    private Classroom classroom;
    @Column(name = "student_id", nullable = false)
    private Long studentId;
    @Column(nullable = false)
    private LocalDate enrolledOn;
    @Column(name = "ended_on")
    private LocalDate endedOn;

    protected Enrollment() {}

    Enrollment(Classroom classroom, Long studentId, LocalDate enrolledOn) {
        this.classroom = classroom;
        this.studentId = studentId;
        this.enrolledOn = enrolledOn;
    }

    LocalDate enrolledOn() { return enrolledOn; }
    LocalDate endedOn() { return endedOn; }

    public record View(Long id, Long classroomId, Long studentId, LocalDate enrolledOn, LocalDate endedOn) {}

    View view() {
        return new View(id, classroom.getId(), studentId, enrolledOn, endedOn);
    }

    void end(LocalDate date) { endedOn = date; }
}
