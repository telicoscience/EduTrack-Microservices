package br.com.telico.classroom_service.model;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "teaching_assignments")
public class TeachingAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private Teacher teacher;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "classroom_id", nullable = false)
    private Classroom classroom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subject_id", nullable = false)
    private Subject subject;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "academic_period_id", nullable = false)
    private AcademicPeriod academicPeriod;

    private Integer weeklyHours;

    private LocalDate startDate;

    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TeachingAssignmentStatus status = TeachingAssignmentStatus.ACTIVE;

    @Column(name = "active_assignment_key", unique = true, length = 128)
    private String activeAssignmentKey;

    public static String buildActiveKey(Long teacherId, Long classroomId, Long subjectId, Long academicPeriodId) {
        return teacherId + ":" + classroomId + ":" + subjectId + ":" + academicPeriodId;
    }

    public TeachingAssignment() {
    }

    public TeachingAssignment(
            Long id,
            Teacher teacher,
            Classroom classroom,
            Subject subject,
            AcademicPeriod academicPeriod,
            Integer weeklyHours,
            LocalDate startDate,
            LocalDate endDate,
            TeachingAssignmentStatus status
    ) {
        this.id = id;
        this.teacher = teacher;
        this.classroom = classroom;
        this.subject = subject;
        this.academicPeriod = academicPeriod;
        this.weeklyHours = weeklyHours;
        this.startDate = startDate;
        this.endDate = endDate;
        this.status = status != null ? status : TeachingAssignmentStatus.ACTIVE;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Teacher getTeacher() {
        return teacher;
    }

    public void setTeacher(Teacher teacher) {
        this.teacher = teacher;
    }

    public Classroom getClassroom() {
        return classroom;
    }

    public void setClassroom(Classroom classroom) {
        this.classroom = classroom;
    }

    public Subject getSubject() {
        return subject;
    }

    public void setSubject(Subject subject) {
        this.subject = subject;
    }

    public AcademicPeriod getAcademicPeriod() {
        return academicPeriod;
    }

    public void setAcademicPeriod(AcademicPeriod academicPeriod) {
        this.academicPeriod = academicPeriod;
    }

    public Integer getWeeklyHours() {
        return weeklyHours;
    }

    public void setWeeklyHours(Integer weeklyHours) {
        this.weeklyHours = weeklyHours;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public TeachingAssignmentStatus getStatus() {
        return status;
    }

    public void setStatus(TeachingAssignmentStatus status) {
        this.status = status;
    }

    public String getActiveAssignmentKey() {
        return activeAssignmentKey;
    }

    public void setActiveAssignmentKey(String activeAssignmentKey) {
        this.activeAssignmentKey = activeAssignmentKey;
    }
}
