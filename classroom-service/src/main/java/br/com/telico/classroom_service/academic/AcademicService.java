package br.com.telico.classroom_service.academic;

import br.com.telico.classroom_service.academic.AcademicRequests.*;
import br.com.telico.classroom_service.exception.ClassroomNotFoundException;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

@Service
@Transactional(readOnly = true)
public class AcademicService {
    private final ClassroomRepository classrooms;
    private final SubjectRepository subjects;
    private final AcademicPeriodRepository periods;
    private final TeachingAssignmentRepository assignments;
    private final EnrollmentRepository enrollments;
    private final StudentDirectory students;

    public AcademicService(ClassroomRepository classrooms, SubjectRepository subjects,
            AcademicPeriodRepository periods, TeachingAssignmentRepository assignments,
            EnrollmentRepository enrollments, StudentDirectory students) {
        this.classrooms = classrooms;
        this.subjects = subjects;
        this.periods = periods;
        this.assignments = assignments;
        this.enrollments = enrollments;
        this.students = students;
    }

    @Transactional
    public Subject createSubject(CreateSubject request) {
        String code = request.code().strip().toUpperCase(Locale.ROOT);
        return subjects.save(new Subject(code, request.name().strip()));
    }

    public List<Subject> subjects() {
        return subjects.findAll(Sort.by("name", "id"));
    }

    @Transactional
    public AcademicPeriod createPeriod(CreatePeriod request) {
        if (request.endsOn().isBefore(request.startsOn())) {
            throw new ResponseStatusException(BAD_REQUEST, "End date must not precede start date.");
        }
        return periods.save(new AcademicPeriod(request.schoolYear(), request.name().strip(),
                request.startsOn(), request.endsOn()));
    }

    public List<AcademicPeriod> periods(int schoolYear) {
        return periods.findBySchoolYearOrderByStartsOn(schoolYear);
    }

    @Transactional
    public TeachingAssignment.View assign(Long classroomId, AssignTeacher request) {
        Classroom classroom = lockClassroom(classroomId);
        Subject subject = subjects.findById(request.subjectId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Subject not found."));
        AcademicPeriod period = periods.findById(request.periodId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Academic period not found."));
        if (!Objects.equals(classroom.getSchoolYear(), period.getSchoolYear())) {
            throw new ResponseStatusException(CONFLICT, "Classroom and period must share the school year.");
        }
        return assignments.save(new TeachingAssignment(classroom, subject, period, request.teacherId())).view();
    }

    public List<TeachingAssignment.View> assignments(Long classroomId) {
        requireClassroom(classroomId);
        return assignments.findByClassroomIdOrderById(classroomId).stream()
                .map(TeachingAssignment::view).toList();
    }

    @Transactional
    public Enrollment.View enroll(Long classroomId, Long studentId, LocalDate date) {
        // Check the external ID before acquiring the local capacity lock.
        students.requireStudent(studentId);
        Classroom classroom = lockClassroom(classroomId);
        var previous = enrollments.findFirstByClassroomIdAndStudentIdOrderByIdDesc(classroomId, studentId);
        if (previous.isPresent()) {
            LocalDate end = previous.get().endedOn();
            if (end == null) throw new ResponseStatusException(CONFLICT, "Student already enrolled.");
            if (date.isBefore(end)) throw new ResponseStatusException(CONFLICT, "Enrollment dates overlap.");
        }
        if (classroom.getCapacity() != null &&
                enrollments.countByClassroomIdAndEndedOnIsNull(classroomId) >= classroom.getCapacity()) {
            throw new ResponseStatusException(CONFLICT, "Classroom is full.");
        }
        return enrollments.save(new Enrollment(classroom, studentId, date)).view();
    }

    @Transactional
    public void withdraw(Long classroomId, Long studentId, LocalDate date) {
        lockClassroom(classroomId);
        Enrollment enrollment = enrollments.findFirstByClassroomIdAndStudentIdOrderByIdDesc(classroomId, studentId)
                .filter(row -> row.endedOn() == null)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Active enrollment not found."));
        if (date.isBefore(enrollment.enrolledOn())) {
            throw new ResponseStatusException(BAD_REQUEST, "Withdrawal precedes enrollment.");
        }
        enrollment.end(date);
    }

    public List<Enrollment.View> roster(Long classroomId, boolean history) {
        requireClassroom(classroomId);
        var rows = history ? enrollments.findByClassroomIdOrderById(classroomId)
                : enrollments.findByClassroomIdAndEndedOnIsNullOrderById(classroomId);
        return rows.stream().map(Enrollment::view).toList();
    }

    public boolean hasActiveEnrollment(Long studentId) {
        return enrollments.existsByStudentIdAndEndedOnIsNull(studentId);
    }

    private Classroom lockClassroom(Long id) {
        return classrooms.findForUpdateById(id).orElseThrow(() -> new ClassroomNotFoundException(id));
    }

    private void requireClassroom(Long id) {
        if (!classrooms.existsById(id)) throw new ClassroomNotFoundException(id);
    }
}
