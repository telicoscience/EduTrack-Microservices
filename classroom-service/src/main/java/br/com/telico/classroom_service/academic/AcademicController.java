package br.com.telico.classroom_service.academic;

import br.com.telico.classroom_service.academic.AcademicRequests.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.HttpStatus.*;

@RestController
@CrossOrigin(origins = "http://localhost:5173")
public class AcademicController {
    private final AcademicService service;

    public AcademicController(AcademicService service) {
        this.service = service;
    }

    @PostMapping("/subjects")
    @ResponseStatus(CREATED)
    public Subject createSubject(@Valid @RequestBody CreateSubject request) {
        return service.createSubject(request);
    }

    @GetMapping("/subjects")
    public List<Subject> subjects() {
        return service.subjects();
    }

    @PostMapping("/academic-periods")
    @ResponseStatus(CREATED)
    public AcademicPeriod createPeriod(@Valid @RequestBody CreatePeriod request) {
        return service.createPeriod(request);
    }

    @GetMapping("/academic-periods")
    public List<AcademicPeriod> periods(@RequestParam @Positive int schoolYear) {
        return service.periods(schoolYear);
    }

    @PostMapping("/classrooms/{id}/assignments")
    @ResponseStatus(CREATED)
    public TeachingAssignment.View assign(@PathVariable Long id, @Valid @RequestBody AssignTeacher request) {
        return service.assign(id, request);
    }

    @GetMapping("/classrooms/{id}/assignments")
    public List<TeachingAssignment.View> assignments(@PathVariable Long id) {
        return service.assignments(id);
    }

    @PostMapping("/classrooms/{id}/students/{studentId}")
    @ResponseStatus(CREATED)
    public Enrollment.View enroll(@PathVariable Long id, @PathVariable @Positive Long studentId,
            @RequestParam(required = false) LocalDate enrolledOn) {
        return service.enroll(id, studentId, enrolledOn == null ? LocalDate.now() : enrolledOn);
    }

    @DeleteMapping("/classrooms/{id}/students/{studentId}")
    @ResponseStatus(NO_CONTENT)
    public void withdraw(@PathVariable Long id, @PathVariable @Positive Long studentId,
            @RequestParam(required = false) LocalDate endedOn) {
        service.withdraw(id, studentId, endedOn == null ? LocalDate.now() : endedOn);
    }

    @GetMapping("/classrooms/{id}/students")
    public List<Enrollment.View> roster(@PathVariable Long id,
            @RequestParam(defaultValue = "false") boolean history) {
        return service.roster(id, history);
    }

    @GetMapping("/enrollments/active")
    public boolean hasActiveEnrollment(@RequestParam @Positive Long studentId) {
        return service.hasActiveEnrollment(studentId);
    }
}
