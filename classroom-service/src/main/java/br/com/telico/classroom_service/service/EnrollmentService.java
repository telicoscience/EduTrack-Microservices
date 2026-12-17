package br.com.telico.classroom_service.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.client.StudentServiceClient;
import br.com.telico.classroom_service.dto.CreateEnrollmentRequest;
import br.com.telico.classroom_service.dto.EnrollmentResponse;
import br.com.telico.classroom_service.dto.TransferEnrollmentRequest;
import br.com.telico.classroom_service.dto.UpdateEnrollmentStatusRequest;
import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.Enrollment;
import br.com.telico.classroom_service.model.EnrollmentStatus;
import br.com.telico.classroom_service.repository.EnrollmentRepository;

@Service
public class EnrollmentService {

    private final EnrollmentRepository enrollmentRepository;
    private final ClassroomService classroomService;
    private final AcademicPeriodService academicPeriodService;
    private final StudentServiceClient studentServiceClient;

    public EnrollmentService(
            EnrollmentRepository enrollmentRepository,
            ClassroomService classroomService,
            AcademicPeriodService academicPeriodService,
            StudentServiceClient studentServiceClient
    ) {
        this.enrollmentRepository = enrollmentRepository;
        this.classroomService = classroomService;
        this.academicPeriodService = academicPeriodService;
        this.studentServiceClient = studentServiceClient;
    }

    @Transactional(readOnly = true)
    public List<EnrollmentResponse> findAll(
            Long studentId,
            Long classroomId,
            Long academicPeriodId,
            EnrollmentStatus status
    ) {
        return enrollmentRepository.findFiltered(studentId, classroomId, academicPeriodId, status)
                .stream()
                .map(EnrollmentResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EnrollmentResponse> findStudentHistory(Long studentId) {
        return enrollmentRepository.findFiltered(studentId, null, null, null)
                .stream()
                .map(EnrollmentResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EnrollmentResponse> findClassroomEnrollments(
            Long classroomId,
            Long academicPeriodId,
            EnrollmentStatus status
    ) {
        classroomService.findById(classroomId);
        return enrollmentRepository.findFiltered(null, classroomId, academicPeriodId, status)
                .stream()
                .map(EnrollmentResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public EnrollmentResponse findById(Long id) {
        Enrollment enrollment = enrollmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Enrollment", id));
        return EnrollmentResponse.from(enrollment);
    }

    @Transactional
    public EnrollmentResponse create(CreateEnrollmentRequest request) {
        Classroom classroom = classroomService.findById(request.getClassroomId());
        AcademicPeriod period = academicPeriodService.findEntityById(request.getAcademicPeriodId());

        if (period.getStatus() == AcademicPeriodStatus.CLOSED) {
            throw new BusinessRuleException("Cannot create enrollments in a closed academic period");
        }

        // Validate external student reference via student-service REST contract
        studentServiceClient.verifyStudentExists(request.getStudentId());

        boolean alreadyActiveInPeriod = enrollmentRepository
                .existsByStudentIdAndAcademicPeriodIdAndStatus(
                        request.getStudentId(),
                        period.getId(),
                        EnrollmentStatus.ACTIVE
                );
        if (alreadyActiveInPeriod) {
            throw new DuplicateResourceException(
                    "Student " + request.getStudentId()
                            + " already has an ACTIVE enrollment in academic period " + period.getCode()
            );
        }

        enforceCapacity(classroom, period);

        LocalDate enrollmentDate = request.getEnrollmentDate() != null
                ? request.getEnrollmentDate()
                : LocalDate.now();

        Enrollment enrollment = new Enrollment();
        enrollment.setStudentId(request.getStudentId());
        enrollment.setClassroom(classroom);
        enrollment.setAcademicPeriod(period);
        enrollment.setEnrollmentDate(enrollmentDate);
        enrollment.setStatus(EnrollmentStatus.ACTIVE);
        enrollment.setStatusChangedAt(Instant.now());
        enrollment.setStatusReason("Initial enrollment");

        return EnrollmentResponse.from(enrollmentRepository.save(enrollment));
    }

    @Transactional
    public EnrollmentResponse updateStatus(Long id, UpdateEnrollmentStatusRequest request) {
        Enrollment enrollment = enrollmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Enrollment", id));

        if (enrollment.getStatus() != EnrollmentStatus.ACTIVE) {
            throw new BusinessRuleException(
                    "Enrollment with terminal status " + enrollment.getStatus()
                            + " cannot be changed; academic history is immutable"
            );
        }
        if (request.getStatus() == EnrollmentStatus.ACTIVE) {
            throw new BusinessRuleException("Enrollment is already ACTIVE");
        }

        enrollment.setStatus(request.getStatus());
        enrollment.setStatusChangedAt(Instant.now());
        enrollment.setStatusReason(trimToNull(request.getReason()));

        return EnrollmentResponse.from(enrollmentRepository.save(enrollment));
    }

    @Transactional
    public EnrollmentResponse transfer(Long id, TransferEnrollmentRequest request) {
        Enrollment current = enrollmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Enrollment", id));

        if (current.getStatus() != EnrollmentStatus.ACTIVE) {
            throw new BusinessRuleException("Only ACTIVE enrollments can be transferred");
        }
        if (current.getClassroom().getId().equals(request.getTargetClassroomId())) {
            throw new BusinessRuleException("Target classroom must differ from current classroom");
        }

        AcademicPeriod period = current.getAcademicPeriod();
        if (period.getStatus() == AcademicPeriodStatus.CLOSED) {
            throw new BusinessRuleException("Cannot transfer enrollment in a closed academic period");
        }

        Classroom targetClassroom = classroomService.findById(request.getTargetClassroomId());
        enforceCapacity(targetClassroom, period);

        Instant now = Instant.now();
        String reason = trimToNull(request.getReason());
        current.setStatus(EnrollmentStatus.TRANSFERRED);
        current.setStatusChangedAt(now);
        current.setStatusReason(reason != null ? reason : "Transferred to classroom " + targetClassroom.getId());
        enrollmentRepository.save(current);

        Enrollment next = new Enrollment();
        next.setStudentId(current.getStudentId());
        next.setClassroom(targetClassroom);
        next.setAcademicPeriod(period);
        next.setEnrollmentDate(request.getTransferDate() != null ? request.getTransferDate() : LocalDate.now());
        next.setStatus(EnrollmentStatus.ACTIVE);
        next.setStatusChangedAt(now);
        next.setStatusReason(reason != null ? reason : "Transferred from classroom " + current.getClassroom().getId());

        return EnrollmentResponse.from(enrollmentRepository.save(next));
    }

    private void enforceCapacity(Classroom classroom, AcademicPeriod period) {
        if (classroom.getCapacity() != null) {
            long activeCount = enrollmentRepository.countByClassroomIdAndAcademicPeriodIdAndStatus(
                    classroom.getId(),
                    period.getId(),
                    EnrollmentStatus.ACTIVE
            );
            if (activeCount >= classroom.getCapacity()) {
                throw new DuplicateResourceException(
                        "Classroom " + classroom.getName() + " has reached its maximum capacity ("
                                + classroom.getCapacity() + ") for period " + period.getCode()
                );
            }
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
