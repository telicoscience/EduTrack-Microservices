package br.com.telico.student_service.guardian;

import jakarta.validation.constraints.Positive;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

// Synthetic data only. No unauthenticated self-linking route in the default profile.
@Profile("academic-demo")
@RestController
@RequestMapping("/demo/guardians/{guardianId}/students/{studentId}")
public class GuardianDemoController {
    private final GuardianService service;

    public GuardianDemoController(GuardianService service) {
        this.service = service;
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void link(@PathVariable @Positive Long guardianId, @PathVariable @Positive Long studentId) {
        service.link(guardianId, studentId);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable @Positive Long guardianId, @PathVariable @Positive Long studentId) {
        service.revoke(guardianId, studentId);
    }

    @GetMapping("/access")
    public boolean access(@PathVariable @Positive Long guardianId, @PathVariable @Positive Long studentId,
            @RequestParam GuardianService.Action action) {
        return service.allows(guardianId, studentId, action);
    }
}
