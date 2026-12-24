package br.com.telico.student_service.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.student_service.dto.CreateStudentRequest;
import br.com.telico.student_service.dto.StudentResponse;
import br.com.telico.student_service.security.AuthenticatedUser;
import br.com.telico.student_service.security.StudentAccessPolicy;
import br.com.telico.student_service.service.StudentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/students")
@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:8088", "http://127.0.0.1:8088"})
@Tag(name = "Students", description = "Role-protected student profiles with LGPD data minimization")
public class StudentController {

    private final StudentService studentService;
    private final StudentAccessPolicy accessPolicy;

    public StudentController(StudentService studentService, StudentAccessPolicy accessPolicy) {
        this.studentService = studentService;
        this.accessPolicy = accessPolicy;
    }

    @GetMapping
    @Operation(summary = "List accessible students", description = "Returns all students for MANAGER/TEACHER (CPF redacted for TEACHER), own profile for STUDENT, or active dependents for GUARDIAN.")
    public List<StudentResponse> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return accessPolicy.listAccessibleStudents(user);
    }

    @GetMapping("/me")
    @Operation(summary = "Get current authenticated student profile")
    public StudentResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
        return accessPolicy.getCurrentStudentProfile(user);
    }

    @GetMapping("/search")
    @Operation(summary = "Search students by name (MANAGER and TEACHER)")
    public List<StudentResponse> searchByName(
            @RequestParam String name,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return accessPolicy.searchStudents(name, user);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get student by ID", description = "Enforces role ownership and masks/redacts CPF for non-manager roles.")
    public StudentResponse getStudentById(
            @PathVariable Long id,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return accessPolicy.getAccessibleStudent(id, user);
    }

    @PostMapping
    @Operation(summary = "Create student (MANAGER only)")
    public StudentResponse create(@Valid @RequestBody CreateStudentRequest request) {
        return StudentResponse.full(studentService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update student (MANAGER only)")
    public StudentResponse update(@PathVariable Long id, @Valid @RequestBody CreateStudentRequest request) {
        return StudentResponse.full(studentService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete student (MANAGER only)")
    public void delete(@PathVariable Long id) {
        studentService.delete(id);
    }
}
