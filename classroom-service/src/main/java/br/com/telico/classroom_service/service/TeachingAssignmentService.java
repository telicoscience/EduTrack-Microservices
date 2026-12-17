package br.com.telico.classroom_service.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.dto.TeachingAssignmentRequest;
import br.com.telico.classroom_service.dto.TeachingAssignmentResponse;
import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.Subject;
import br.com.telico.classroom_service.model.Teacher;
import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;

@Service
public class TeachingAssignmentService {

    private final TeachingAssignmentRepository assignmentRepository;
    private final TeacherService teacherService;
    private final ClassroomService classroomService;
    private final SubjectService subjectService;
    private final AcademicPeriodService academicPeriodService;

    public TeachingAssignmentService(
            TeachingAssignmentRepository assignmentRepository,
            TeacherService teacherService,
            ClassroomService classroomService,
            SubjectService subjectService,
            AcademicPeriodService academicPeriodService
    ) {
        this.assignmentRepository = assignmentRepository;
        this.teacherService = teacherService;
        this.classroomService = classroomService;
        this.subjectService = subjectService;
        this.academicPeriodService = academicPeriodService;
    }

    @Transactional(readOnly = true)
    public List<TeachingAssignmentResponse> findAll(
            Long teacherId,
            Long classroomId,
            Long subjectId,
            Long academicPeriodId,
            TeachingAssignmentStatus status
    ) {
        return assignmentRepository.findFiltered(teacherId, classroomId, subjectId, academicPeriodId, status)
                .stream()
                .map(TeachingAssignmentResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public TeachingAssignmentResponse findById(Long id) {
        TeachingAssignment assignment = assignmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("TeachingAssignment", id));
        return TeachingAssignmentResponse.from(assignment);
    }

    @Transactional
    public TeachingAssignmentResponse create(TeachingAssignmentRequest request) {
        Teacher teacher = teacherService.findEntityById(request.getTeacherId());
        Classroom classroom = classroomService.findById(request.getClassroomId());
        Subject subject = subjectService.findEntityById(request.getSubjectId());
        AcademicPeriod period = academicPeriodService.findEntityById(request.getAcademicPeriodId());

        if (!Boolean.TRUE.equals(teacher.getActive())) {
            throw new BusinessRuleException("Inactive teacher cannot receive a new teaching assignment");
        }
        if (!Boolean.TRUE.equals(subject.getActive())) {
            throw new BusinessRuleException("Inactive subject cannot be assigned");
        }
        if (period.getStatus() == AcademicPeriodStatus.CLOSED) {
            throw new BusinessRuleException("Cannot create teaching assignments in a closed academic period");
        }

        boolean duplicate = assignmentRepository
                .existsByTeacherIdAndClassroomIdAndSubjectIdAndAcademicPeriodIdAndStatus(
                        teacher.getId(),
                        classroom.getId(),
                        subject.getId(),
                        period.getId(),
                        TeachingAssignmentStatus.ACTIVE
                );
        if (duplicate) {
            throw new DuplicateResourceException(
                    "Active teaching assignment already exists for this teacher, classroom, subject and academic period"
            );
        }

        LocalDate effectiveStart = request.getStartDate() != null ? request.getStartDate() : period.getStartDate();
        LocalDate effectiveEnd = request.getEndDate() != null ? request.getEndDate() : period.getEndDate();
        validateDatesWithinPeriod(effectiveStart, effectiveEnd, period);

        TeachingAssignment assignment = new TeachingAssignment();
        assignment.setTeacher(teacher);
        assignment.setClassroom(classroom);
        assignment.setSubject(subject);
        assignment.setAcademicPeriod(period);
        assignment.setWeeklyHours(request.getWeeklyHours());
        assignment.setStartDate(effectiveStart);
        assignment.setEndDate(effectiveEnd);
        assignment.setStatus(TeachingAssignmentStatus.ACTIVE);
        assignment.setActiveAssignmentKey(TeachingAssignment.buildActiveKey(
                teacher.getId(), classroom.getId(), subject.getId(), period.getId()
        ));

        return TeachingAssignmentResponse.from(assignmentRepository.saveAndFlush(assignment));
    }

    @Transactional
    public TeachingAssignmentResponse deactivate(Long id) {
        TeachingAssignment assignment = assignmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("TeachingAssignment", id));
        assignment.setStatus(TeachingAssignmentStatus.INACTIVE);
        assignment.setActiveAssignmentKey(null);
        return TeachingAssignmentResponse.from(assignmentRepository.saveAndFlush(assignment));
    }

    private void validateDatesWithinPeriod(LocalDate startDate, LocalDate endDate, AcademicPeriod period) {
        if (startDate.isAfter(endDate)) {
            throw new BusinessRuleException("Assignment startDate cannot be after endDate");
        }
        if (startDate.isBefore(period.getStartDate()) || endDate.isAfter(period.getEndDate())) {
            throw new BusinessRuleException(
                    "Assignment dates must fall within the academic period range ("
                            + period.getStartDate() + " to " + period.getEndDate() + ")"
            );
        }
    }
}
