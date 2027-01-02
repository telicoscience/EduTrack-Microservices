package br.com.telico.classroom_service.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.exception.BusinessRuleException;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.Enrollment;
import br.com.telico.classroom_service.model.EnrollmentStatus;
import br.com.telico.classroom_service.model.PreEnrollmentRequest;
import br.com.telico.classroom_service.repository.AcademicPeriodRepository;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.PreEnrollmentRequestRepository;
import br.com.telico.classroom_service.security.AuthenticatedUser;

/**
 * Concurrency-safe online pre-enrollment waitlist, seat control, batch re-enrollment,
 * and inter-school network transfer workflows (Epic #138 / Issue #142).
 */
@Service
public class NetworkEnrollmentService {

    public record PreEnrollmentResponse(
            Long id,
            String protocolCode,
            Long studentId,
            String applicantName,
            String preferredSchoolCode,
            String secondarySchoolCode,
            String desiredGrade,
            Long academicPeriodId,
            String status,
            Integer waitlistPosition,
            Long allocatedClassroomId,
            Long allocatedEnrollmentId
    ) {}

    public record ClassroomSeatInfo(
            Long classroomId,
            String schoolCode,
            String classroomName,
            String grade,
            int capacity,
            long occupiedSeats,
            long availableSeats
    ) {}

    public record SeatAvailabilityResponse(
            String schoolCode,
            Long academicPeriodId,
            int totalCapacity,
            long totalOccupied,
            long totalAvailable,
            List<ClassroomSeatInfo> classrooms
    ) {}

    public record BatchReenrollResponse(
            boolean dryRun,
            Long sourceClassroomId,
            Long targetClassroomId,
            Long targetPeriodId,
            int eligibleCount,
            int alreadyEnrolledCount,
            int enrolledCount,
            int availableSeatsBefore,
            boolean capacitySufficient,
            List<Long> studentIdsProcessed
    ) {}

    public record NetworkTransferResponse(
            Long closedEnrollmentId,
            Long newEnrollmentId,
            Long studentId,
            String fromSchoolCode,
            String toSchoolCode,
            Long fromClassroomId,
            Long toClassroomId,
            Instant transferredAt
    ) {}

    private final PreEnrollmentRequestRepository preEnrollmentRepository;
    private final ClassroomRepository classroomRepository;
    private final AcademicPeriodRepository periodRepository;
    private final EnrollmentRepository enrollmentRepository;

    public NetworkEnrollmentService(
            PreEnrollmentRequestRepository preEnrollmentRepository,
            ClassroomRepository classroomRepository,
            AcademicPeriodRepository periodRepository,
            EnrollmentRepository enrollmentRepository
    ) {
        this.preEnrollmentRepository = preEnrollmentRepository;
        this.classroomRepository = classroomRepository;
        this.periodRepository = periodRepository;
        this.enrollmentRepository = enrollmentRepository;
    }

    @Transactional
    public PreEnrollmentResponse submitPreEnrollment(
            Long studentId,
            String applicantName,
            String preferredSchoolCode,
            String secondarySchoolCode,
            String desiredGrade,
            Long academicPeriodId,
            AuthenticatedUser actor
    ) {
        if (studentId == null || applicantName == null || applicantName.isBlank()
                || preferredSchoolCode == null || preferredSchoolCode.isBlank()
                || desiredGrade == null || desiredGrade.isBlank()
                || academicPeriodId == null) {
            throw new BusinessRuleException("studentId, applicantName, preferredSchoolCode, desiredGrade, and academicPeriodId are required");
        }
        periodRepository.findById(academicPeriodId)
                .orElseThrow(() -> new ResourceNotFoundException("AcademicPeriod", academicPeriodId));

        Instant now = Instant.now();
        PreEnrollmentRequest req = new PreEnrollmentRequest();
        req.setProtocolCode("PRE-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        req.setStudentId(studentId);
        req.setApplicantName(applicantName.trim());
        req.setPreferredSchoolCode(preferredSchoolCode.trim().toUpperCase());
        req.setSecondarySchoolCode(secondarySchoolCode == null || secondarySchoolCode.isBlank()
                ? null : secondarySchoolCode.trim().toUpperCase());
        req.setDesiredGrade(desiredGrade.trim());
        req.setAcademicPeriodId(academicPeriodId);
        req.setStatus("WAITLISTED");
        req.setRequestedByUserId(actor != null ? actor.userId() : null);
        req.setCreatedAt(now);
        req.setUpdatedAt(now);
        PreEnrollmentRequest saved = preEnrollmentRepository.saveAndFlush(req);
        return toPreEnrollmentResponse(saved);
    }

    @Transactional(readOnly = true)
    public PreEnrollmentResponse getByProtocol(String protocolCode) {
        PreEnrollmentRequest req = preEnrollmentRepository.findByProtocolCode(protocolCode.trim().toUpperCase())
                .orElseThrow(() -> new ResourceNotFoundException("PreEnrollmentRequest", 0L));
        return toPreEnrollmentResponse(req);
    }

    @Transactional
    public PreEnrollmentResponse allocateSeat(Long preEnrollmentId, Long targetClassroomId) {
        PreEnrollmentRequest req = preEnrollmentRepository.findById(preEnrollmentId)
                .orElseThrow(() -> new ResourceNotFoundException("PreEnrollmentRequest", preEnrollmentId));
        if (!"WAITLISTED".equals(req.getStatus())) {
            throw new BusinessRuleException("Pre-enrollment request is not WAITLISTED (current: " + req.getStatus() + ")");
        }

        // Pessimistic write lock guarantees concurrent allocations never exceed capacity
        Classroom classroom = classroomRepository.findByIdForUpdate(targetClassroomId)
                .orElseThrow(() -> new ResourceNotFoundException("Classroom", targetClassroomId));
        AcademicPeriod period = periodRepository.findById(req.getAcademicPeriodId())
                .orElseThrow(() -> new ResourceNotFoundException("AcademicPeriod", req.getAcademicPeriodId()));

        long occupied = enrollmentRepository.countByClassroomIdAndAcademicPeriodIdAndStatus(
                classroom.getId(), period.getId(), EnrollmentStatus.ACTIVE);
        if (classroom.getCapacity() != null && occupied >= classroom.getCapacity()) {
            throw new BusinessRuleException("Classroom capacity (" + classroom.getCapacity() + ") is full");
        }
        if (enrollmentRepository.existsByStudentIdAndAcademicPeriodIdAndStatus(
                req.getStudentId(), period.getId(), EnrollmentStatus.ACTIVE)) {
            throw new DuplicateResourceException("Student already has an ACTIVE enrollment in this academic period");
        }

        Enrollment enrollment = new Enrollment(
                null, req.getStudentId(), classroom, period, LocalDate.now(),
                EnrollmentStatus.ACTIVE, Instant.now(), null
        );
        enrollment.setActiveStudentPeriodKey(Enrollment.buildActiveKey(req.getStudentId(), period.getId()));
        Enrollment savedEnrollment = enrollmentRepository.saveAndFlush(enrollment);

        req.setStatus("ALLOCATED");
        req.setAllocatedClassroomId(classroom.getId());
        req.setAllocatedEnrollmentId(savedEnrollment.getId());
        req.setUpdatedAt(Instant.now());
        return toPreEnrollmentResponse(preEnrollmentRepository.saveAndFlush(req));
    }

    @Transactional(readOnly = true)
    public SeatAvailabilityResponse getSeatAvailability(String schoolCode, Long academicPeriodId) {
        String normalized = (schoolCode == null || schoolCode.isBlank()) ? null : schoolCode.trim().toUpperCase();
        List<Classroom> classrooms = classroomRepository.findAll().stream()
                .filter(c -> normalized == null || (c.getSchoolCode() != null && normalized.equalsIgnoreCase(c.getSchoolCode())))
                .toList();

        List<ClassroomSeatInfo> infos = new ArrayList<>();
        int totalCap = 0;
        long totalOcc = 0;
        for (Classroom c : classrooms) {
            int cap = c.getCapacity() != null ? c.getCapacity() : 0;
            long occ = academicPeriodId != null
                    ? enrollmentRepository.countByClassroomIdAndAcademicPeriodIdAndStatus(c.getId(), academicPeriodId, EnrollmentStatus.ACTIVE)
                    : enrollmentRepository.findFiltered(null, c.getId(), null, EnrollmentStatus.ACTIVE).size();
            long avail = Math.max(0, cap - occ);
            totalCap += cap;
            totalOcc += occ;
            infos.add(new ClassroomSeatInfo(c.getId(), c.getSchoolCode(), c.getName(), c.getGrade(), cap, occ, avail));
        }
        return new SeatAvailabilityResponse(normalized, academicPeriodId, totalCap, totalOcc, Math.max(0, totalCap - totalOcc), infos);
    }

    @Transactional
    public BatchReenrollResponse batchReenroll(
            Long sourceClassroomId,
            Long sourcePeriodId,
            Long targetClassroomId,
            Long targetPeriodId,
            boolean dryRun
    ) {
        Classroom targetClassroom = dryRun
                ? classroomRepository.findById(targetClassroomId)
                        .orElseThrow(() -> new ResourceNotFoundException("Classroom", targetClassroomId))
                : classroomRepository.findByIdForUpdate(targetClassroomId)
                        .orElseThrow(() -> new ResourceNotFoundException("Classroom", targetClassroomId));
        AcademicPeriod targetPeriod = periodRepository.findById(targetPeriodId)
                .orElseThrow(() -> new ResourceNotFoundException("AcademicPeriod", targetPeriodId));

        List<Enrollment> sourceEnrollments = enrollmentRepository.findFiltered(
                null, sourceClassroomId, sourcePeriodId, EnrollmentStatus.ACTIVE);

        List<Long> eligibleStudents = new ArrayList<>();
        int alreadyEnrolled = 0;
        for (Enrollment src : sourceEnrollments) {
            if (enrollmentRepository.existsByStudentIdAndAcademicPeriodIdAndStatus(
                    src.getStudentId(), targetPeriodId, EnrollmentStatus.ACTIVE)) {
                alreadyEnrolled++;
            } else {
                eligibleStudents.add(src.getStudentId());
            }
        }

        long occupiedTarget = enrollmentRepository.countByClassroomIdAndAcademicPeriodIdAndStatus(
                targetClassroom.getId(), targetPeriodId, EnrollmentStatus.ACTIVE);
        int capacity = targetClassroom.getCapacity() != null ? targetClassroom.getCapacity() : Integer.MAX_VALUE;
        int availableBefore = (int) Math.max(0, capacity - occupiedTarget);
        boolean sufficient = eligibleStudents.size() <= availableBefore;

        if (dryRun) {
            return new BatchReenrollResponse(
                    true, sourceClassroomId, targetClassroomId, targetPeriodId,
                    eligibleStudents.size(), alreadyEnrolled, 0, availableBefore, sufficient, eligibleStudents
            );
        }

        if (!sufficient) {
            throw new BusinessRuleException("Insufficient seats in destination classroom: need "
                    + eligibleStudents.size() + ", available " + availableBefore);
        }

        List<Long> enrolledIds = new ArrayList<>();
        for (Long sid : eligibleStudents) {
            Enrollment next = new Enrollment(
                    null, sid, targetClassroom, targetPeriod, LocalDate.now(),
                    EnrollmentStatus.ACTIVE, Instant.now(), null
            );
            next.setActiveStudentPeriodKey(Enrollment.buildActiveKey(sid, targetPeriodId));
            enrollmentRepository.saveAndFlush(next);
            enrolledIds.add(sid);
        }

        return new BatchReenrollResponse(
                false, sourceClassroomId, targetClassroomId, targetPeriodId,
                eligibleStudents.size(), alreadyEnrolled, enrolledIds.size(), availableBefore, true, enrolledIds
        );
    }

    @Transactional
    public NetworkTransferResponse networkTransfer(Long enrollmentId, Long targetClassroomId) {
        Enrollment origin = enrollmentRepository.findById(enrollmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Enrollment", enrollmentId));
        if (origin.getStatus() != EnrollmentStatus.ACTIVE) {
            throw new BusinessRuleException("Only ACTIVE enrollments can be transferred across the network");
        }
        if (origin.getClassroom().getId().equals(targetClassroomId)) {
            throw new BusinessRuleException("Destination classroom must differ from origin classroom");
        }

        Classroom destination = classroomRepository.findByIdForUpdate(targetClassroomId)
                .orElseThrow(() -> new ResourceNotFoundException("Classroom", targetClassroomId));
        AcademicPeriod period = origin.getAcademicPeriod();

        long occupiedDest = enrollmentRepository.countByClassroomIdAndAcademicPeriodIdAndStatus(
                destination.getId(), period.getId(), EnrollmentStatus.ACTIVE);
        if (destination.getCapacity() != null && occupiedDest >= destination.getCapacity()) {
            throw new BusinessRuleException("Destination classroom has no available seats");
        }

        Instant now = Instant.now();
        String fromSchool = origin.getClassroom().getSchoolCode();
        Long fromClassroomId = origin.getClassroom().getId();

        // Close origin cleanly preserving historical grades/attendance
        origin.setStatus(EnrollmentStatus.TRANSFERRED);
        origin.setActiveStudentPeriodKey(null);
        origin.setStatusChangedAt(now);
        origin.setStatusReason("Inter-school network transfer to " + destination.getSchoolCode());
        enrollmentRepository.saveAndFlush(origin);

        Enrollment opened = new Enrollment(
                null, origin.getStudentId(), destination, period, LocalDate.now(),
                EnrollmentStatus.ACTIVE, now, null
        );
        opened.setActiveStudentPeriodKey(Enrollment.buildActiveKey(origin.getStudentId(), period.getId()));
        Enrollment savedNew = enrollmentRepository.saveAndFlush(opened);

        return new NetworkTransferResponse(
                origin.getId(),
                savedNew.getId(),
                origin.getStudentId(),
                fromSchool,
                destination.getSchoolCode(),
                fromClassroomId,
                destination.getId(),
                now
        );
    }

    private PreEnrollmentResponse toPreEnrollmentResponse(PreEnrollmentRequest req) {
        Integer position = null;
        if ("WAITLISTED".equals(req.getStatus())) {
            List<PreEnrollmentRequest> queue = preEnrollmentRepository
                    .findByPreferredSchoolCodeAndDesiredGradeAndAcademicPeriodIdAndStatusOrderByCreatedAtAscIdAsc(
                            req.getPreferredSchoolCode(), req.getDesiredGrade(), req.getAcademicPeriodId(), "WAITLISTED");
            for (int i = 0; i < queue.size(); i++) {
                if (queue.get(i).getId().equals(req.getId())) {
                    position = i + 1;
                    break;
                }
            }
        }
        return new PreEnrollmentResponse(
                req.getId(),
                req.getProtocolCode(),
                req.getStudentId(),
                req.getApplicantName(),
                req.getPreferredSchoolCode(),
                req.getSecondarySchoolCode(),
                req.getDesiredGrade(),
                req.getAcademicPeriodId(),
                req.getStatus(),
                position,
                req.getAllocatedClassroomId(),
                req.getAllocatedEnrollmentId()
        );
    }
}
