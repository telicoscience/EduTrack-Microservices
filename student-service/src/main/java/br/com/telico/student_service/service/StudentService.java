package br.com.telico.student_service.service;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import br.com.telico.student_service.messaging.StudentEventPublisher;
import br.com.telico.student_service.model.Student;
import br.com.telico.student_service.repository.StudentRepository;
import br.com.telico.student_service.exception.StudentNotFoundException;
import br.com.telico.student_service.dto.CreateStudentRequest;

@Service
public class StudentService {
   private final StudentRepository studentRepository;
   private final StudentEventPublisher eventPublisher;
   private final LgpdOffboardingService auditService;

   public StudentService(StudentRepository studentRepository) {
       this(studentRepository, null, null);
   }

   public StudentService(StudentRepository studentRepository, StudentEventPublisher eventPublisher) {
       this(studentRepository, eventPublisher, null);
   }

   @Autowired
   public StudentService(
           StudentRepository studentRepository,
           StudentEventPublisher eventPublisher,
           LgpdOffboardingService auditService
   ) {
       this.studentRepository = studentRepository;
       this.eventPublisher = eventPublisher;
       this.auditService = auditService;
   }
        


    public List<Student> findAll() {
        return studentRepository.findAll();
    }

    public Student create(CreateStudentRequest request) {
        Student student = new Student();

        student.setName(request.getName());
        student.setCpf(request.getCpf());
        student.setRegistration(request.getRegistration());
        student.setGrade(request.getGrade());
        student.setClassGroup(request.getClassGroup());
        student.setShift(request.getShift());
        student.setStatus(request.getStatus());
        student.setGuardianName(request.getGuardianName());
        student.setAverageScore(request.getAverageScore());
        student.setAttendanceRate(request.getAttendanceRate());
        student.setIdentityUserId(trimToNull(request.getIdentityUserId()));

        Student saved = studentRepository.save(student);
        if (auditService != null) {
            auditService.recordAudit("STUDENT", saved.getId(), "CREATE", "Student record created");
        }
        if (eventPublisher != null) {
            eventPublisher.publishStudentCreated(saved);
        }
        return saved;
    }

    

    public Student findById(Long id) {
        return studentRepository.findById(id).orElseThrow(() -> new StudentNotFoundException(id));
    }

    public List<Student> searchByName(String name) {
        return studentRepository.findByNameContainingIgnoreCase(name);
    }



    public Student update(Long id, CreateStudentRequest request) {
        Student student = findById(id);

        student.setName(request.getName());
        student.setCpf(request.getCpf());
        student.setRegistration(request.getRegistration());
        student.setGrade(request.getGrade());
        student.setClassGroup(request.getClassGroup());
        student.setShift(request.getShift());
        student.setStatus(request.getStatus());
        student.setGuardianName(request.getGuardianName());
        student.setAverageScore(request.getAverageScore());
        student.setAttendanceRate(request.getAttendanceRate());
        if (request.getIdentityUserId() != null) {
            student.setIdentityUserId(trimToNull(request.getIdentityUserId()));
        }

        return studentRepository.save(student);
    }

    public void delete(Long id) {
        Student student = findById(id);
        studentRepository.delete(student);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
