package br.com.telico.classroom_service.service;

import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.telico.classroom_service.dto.TeacherRequest;
import br.com.telico.classroom_service.dto.TeacherResponse;
import br.com.telico.classroom_service.exception.DuplicateResourceException;
import br.com.telico.classroom_service.exception.ResourceNotFoundException;
import br.com.telico.classroom_service.model.Teacher;
import br.com.telico.classroom_service.repository.TeacherRepository;

@Service
public class TeacherService {

    private final TeacherRepository teacherRepository;

    public TeacherService(TeacherRepository teacherRepository) {
        this.teacherRepository = teacherRepository;
    }

    public List<TeacherResponse> findAll(boolean activeOnly) {
        List<Teacher> teachers = activeOnly ? teacherRepository.findByActiveTrue() : teacherRepository.findAll();
        return teachers.stream().map(TeacherResponse::from).toList();
    }

    public TeacherResponse findById(Long id) {
        return TeacherResponse.from(findEntityById(id));
    }

    public Teacher findEntityById(Long id) {
        return teacherRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Teacher", id));
    }

    @Transactional
    public TeacherResponse create(TeacherRequest request) {
        String employeeCode = normalizeCode(request.getEmployeeCode());
        String email = normalizeEmail(request.getEmail());

        if (teacherRepository.existsByEmployeeCodeIgnoreCase(employeeCode)) {
            throw new DuplicateResourceException("Teacher already exists with employeeCode: " + employeeCode);
        }
        if (teacherRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("Teacher already exists with email: " + email);
        }

        Teacher teacher = new Teacher();
        teacher.setEmployeeCode(employeeCode);
        teacher.setName(request.getName().trim());
        teacher.setEmail(email);
        teacher.setSpecialization(trimToNull(request.getSpecialization()));
        teacher.setIdentityUserId(trimToNull(request.getIdentityUserId()));
        teacher.setActive(request.getActive() != null ? request.getActive() : true);

        return TeacherResponse.from(teacherRepository.save(teacher));
    }

    @Transactional
    public TeacherResponse update(Long id, TeacherRequest request) {
        Teacher teacher = findEntityById(id);
        String employeeCode = normalizeCode(request.getEmployeeCode());
        String email = normalizeEmail(request.getEmail());

        teacherRepository.findByEmployeeCodeIgnoreCase(employeeCode)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new DuplicateResourceException("Teacher already exists with employeeCode: " + employeeCode);
                });

        teacherRepository.findByEmailIgnoreCase(email)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new DuplicateResourceException("Teacher already exists with email: " + email);
                });

        teacher.setEmployeeCode(employeeCode);
        teacher.setName(request.getName().trim());
        teacher.setEmail(email);
        teacher.setSpecialization(trimToNull(request.getSpecialization()));
        teacher.setIdentityUserId(trimToNull(request.getIdentityUserId()));
        if (request.getActive() != null) {
            teacher.setActive(request.getActive());
        }

        return TeacherResponse.from(teacherRepository.save(teacher));
    }

    @Transactional
    public void deactivate(Long id) {
        Teacher teacher = findEntityById(id);
        teacher.setActive(false);
        teacherRepository.save(teacher);
    }

    private String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
