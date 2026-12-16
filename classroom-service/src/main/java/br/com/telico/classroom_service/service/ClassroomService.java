package br.com.telico.classroom_service.service;

import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import br.com.telico.classroom_service.academic.EnrollmentRepository;
import br.com.telico.classroom_service.academic.TeachingAssignmentRepository;

import org.springframework.stereotype.Service;

import br.com.telico.classroom_service.dto.CreateClassroomRequest;
import br.com.telico.classroom_service.exception.ClassroomNotFoundException;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.repository.ClassroomRepository;

@Service
public class ClassroomService {

    private final ClassroomRepository classroomRepository;

    private final EnrollmentRepository enrollments;
    private final TeachingAssignmentRepository assignments;

    public ClassroomService(ClassroomRepository classroomRepository,
            EnrollmentRepository enrollments, TeachingAssignmentRepository assignments) {
        this.enrollments = enrollments;
        this.assignments = assignments;
        this.classroomRepository = classroomRepository;
    }

    public List<Classroom> findAll() {
        return classroomRepository.findAll();
    }

    public Classroom findById(Long id) {
        return classroomRepository.findById(id)
                .orElseThrow(() -> new ClassroomNotFoundException(id));
    }

    public Classroom create(CreateClassroomRequest request) {
        Classroom classroom = new Classroom();

        classroom.setName(request.getName());
        classroom.setGrade(request.getGrade());
        classroom.setSchoolYear(request.getSchoolYear());
        classroom.setShift(request.getShift());
        classroom.setCapacity(request.getCapacity());

        return classroomRepository.save(classroom);
    }

    @Transactional
    public Classroom update(Long id, CreateClassroomRequest request) {
        Classroom classroom = lock(id);
        if (!Objects.equals(classroom.getSchoolYear(), request.getSchoolYear()) && hasRecords(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot change the year of a linked classroom.");
        }
        if (request.getCapacity() != null && request.getCapacity() < enrollments.countByClassroomIdAndEndedOnIsNull(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Capacity is below current enrollment.");
        }

        classroom.setName(request.getName());
        classroom.setGrade(request.getGrade());
        classroom.setSchoolYear(request.getSchoolYear());
        classroom.setShift(request.getShift());
        classroom.setCapacity(request.getCapacity());

        return classroomRepository.save(classroom);
    }

    private Classroom lock(Long id) {
        return classroomRepository.findForUpdateById(id).orElseThrow(() -> new ClassroomNotFoundException(id));
    }

    private boolean hasRecords(Long id) {
        return enrollments.existsByClassroomId(id) || assignments.existsByClassroomId(id);
    }

    @Transactional
    public void delete(Long id) {
        Classroom classroom = lock(id);
        if (hasRecords(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Classroom has enrollment history or assignments.");
        }
        classroomRepository.delete(classroom);
    }
}
