package br.com.telico.grade_service.controller;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.telico.grade_service.service.SchoolDocumentService;
import br.com.telico.grade_service.service.SchoolDocumentService.DocumentVerificationResponse;
import br.com.telico.grade_service.service.SchoolDocumentService.IssueDocumentRequest;
import br.com.telico.grade_service.service.SchoolDocumentService.IssuedDocumentResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/report-cards/documents")
@Tag(name = "Official School Documents", description = "Branded tagged PDF transcripts, declarations, final minutes and public verification codes (#143)")
public class SchoolDocumentController {

    private final SchoolDocumentService documentService;

    public SchoolDocumentController(SchoolDocumentService documentService) {
        this.documentService = documentService;
    }

    @PostMapping("/issue")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Issue a verifiable school document (TRANSCRIPT, 4 DECLARATIONS, FINAL_MINUTES — MANAGER only)")
    public IssuedDocumentResponse issue(@RequestBody IssueDocumentRequest request) {
        return documentService.issueDocument(request);
    }

    @GetMapping("/{verificationCode}/pdf")
    @Operation(summary = "Download branded tagged PDF/UA-1 structural PDF for an issued document")
    public ResponseEntity<byte[]> downloadPdf(
            @PathVariable String verificationCode,
            @RequestParam(defaultValue = "pt-BR") String lang
    ) {
        byte[] pdf = documentService.renderDocumentPdf(verificationCode, lang);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename("edutrack-document-" + verificationCode.trim().toLowerCase() + ".pdf").build());
        return ResponseEntity.ok().headers(headers).body(pdf);
    }

    @GetMapping("/verify/{verificationCode}")
    @Operation(summary = "Public read-only authenticity verification returning minimized metadata with zero student PII")
    public DocumentVerificationResponse verify(@PathVariable String verificationCode) {
        return documentService.verifyCode(verificationCode);
    }
}
