package br.com.telico.classroom_service.controller;

import java.nio.charset.StandardCharsets;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.classroom_service.security.AuthenticatedUser;
import br.com.telico.classroom_service.service.EducacensoExportService;
import br.com.telico.classroom_service.service.EducacensoExportService.EducacensoValidationReport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/reports/educacenso")
@Tag(name = "INEP Educacenso", description = "Versioned INEP Educacenso structural validation and pipe-delimited export (MANAGER only, #141)")
public class EducacensoController {

    private final EducacensoExportService educacensoService;

    public EducacensoController(EducacensoExportService educacensoService) {
        this.educacensoService = educacensoService;
    }

    @GetMapping("/validate")
    @Operation(summary = "Validate school records against INEP Educacenso 2026-v1 layout rules (MANAGER only)")
    public EducacensoValidationReport validate(
            @RequestParam(required = false) String schoolCode,
            @RequestParam(defaultValue = "2026") int censusYear,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return educacensoService.validate(schoolCode, censusYear, user);
    }

    @GetMapping("/export")
    @Operation(summary = "Export deterministic UTF-8 pipe-delimited INEP Educacenso file (Registros 00–60, MANAGER only)")
    public ResponseEntity<byte[]> export(
            @RequestParam String schoolCode,
            @RequestParam(defaultValue = "2026") int censusYear,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        String content = educacensoService.exportPipeDelimited(schoolCode, censusYear, user);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "plain", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("educacenso-" + schoolCode.trim().toLowerCase() + "-" + censusYear + ".txt").build());
        return ResponseEntity.ok().headers(headers).body(content.getBytes(StandardCharsets.UTF_8));
    }
}
