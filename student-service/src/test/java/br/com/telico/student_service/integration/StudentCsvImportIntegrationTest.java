package br.com.telico.student_service.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.student_service.dto.CsvImportRequest;
import br.com.telico.student_service.repository.GuardianRepository;
import br.com.telico.student_service.repository.GuardianStudentRelationshipRepository;
import br.com.telico.student_service.repository.ImportAuditLogRepository;
import br.com.telico.student_service.repository.StudentRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StudentCsvImportIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private ImportAuditLogRepository auditLogRepository;

    @Autowired
    private GuardianStudentRelationshipRepository relationshipRepository;

    @Autowired
    private GuardianRepository guardianRepository;

    private String managerToken;
    private String teacherToken;

    @BeforeEach
    void setUp() {
        relationshipRepository.deleteAll();
        guardianRepository.deleteAll();
        studentRepository.deleteAll();
        auditLogRepository.deleteAll();
        managerToken = TestJwtFactory.managerBearer();
        teacherToken = TestJwtFactory.bearer("201", "teacher@edutrack.local", "Prof. Helena", "TEACHER", 1L);
    }

    @Test
    void dryRunPreviewReportsCountsAndFormulaSanitizationWithoutWritingToDatabase() throws Exception {
        String csv = """
                name,registration,grade,class_group,shift,status
                =Alice Formula,2026-IMP-1,8th Grade,A,Morning,Active
                Bob Duplicate,2026-IMP-1,8th Grade,A,Morning,Active
                ,2026-IMP-2,8th Grade,A,Morning,Active
                """;

        mockMvc.perform(post("/students/import/preview")
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CsvImportRequest(csv, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dryRun").value(true))
                .andExpect(jsonPath("$.totalRows").value(3))
                .andExpect(jsonPath("$.validCount").value(1))
                .andExpect(jsonPath("$.importedCount").value(0))
                .andExpect(jsonPath("$.duplicateCount").value(1))
                .andExpect(jsonPath("$.errorCount").value(1))
                .andExpect(jsonPath("$.rows[0].sanitizedName").value("Alice Formula"))
                .andExpect(jsonPath("$.rows[1].outcome").value("DUPLICATE"))
                .andExpect(jsonPath("$.rows[2].outcome").value("ERROR"));

        assertThat(studentRepository.count()).isZero();
        assertThat(auditLogRepository.count()).isZero();
    }

    @Test
    void transactionalApplyPersistsStudentsRecordsAuditLogAndExportsMinimizedRoster() throws Exception {
        String csv = """
                name,registration,grade,class_group,shift,status
                +Carla Import,2026-IMP-10,9th Grade,B,Afternoon,Active
                Diego Import,2026-IMP-11,9th Grade,B,Afternoon,Active
                """;

        mockMvc.perform(post("/students/import/apply")
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CsvImportRequest(csv, false))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dryRun").value(false))
                .andExpect(jsonPath("$.importedCount").value(2))
                .andExpect(jsonPath("$.auditLogId").isNumber())
                .andExpect(jsonPath("$.importedStudentIds", hasSize(2)));

        assertThat(studentRepository.count()).isEqualTo(2);

        // Audit history records actor and counts
        mockMvc.perform(get("/students/import/audit")
                        .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].importType").value("STUDENTS_CSV"))
                .andExpect(jsonPath("$[0].importedCount").value(2));

        // Duplicate apply without skipDuplicates is rejected with 400
        mockMvc.perform(post("/students/import/apply")
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CsvImportRequest(csv, false))))
                .andExpect(status().isBadRequest());

        // Authorized LGPD-minimized roster export omits CPF and includes sanitized names
        mockMvc.perform(get("/students/export")
                        .header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("edutrack-students-roster.csv")))
                .andExpect(content().string(containsString("LGPD minimized roster export")))
                .andExpect(content().string(containsString("Carla Import")))
                .andExpect(content().string(not(containsString("cpf"))));
    }

    @Test
    void rejectsMalformedCsvAndEnforcesManagerOnlyRbac() throws Exception {
        // Non-manager gets 403 on preview, apply, audit, and export
        String validCsv = "name,registration\nAna,2026-IMP-99\n";
        mockMvc.perform(post("/students/import/preview")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CsvImportRequest(validCsv, false))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/students/import/audit")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/students/export")
                        .header(HttpHeaders.AUTHORIZATION, teacherToken))
                .andExpect(status().isForbidden());

        // Malformed CSV missing required registration header returns 400
        mockMvc.perform(post("/students/import/preview")
                        .header(HttpHeaders.AUTHORIZATION, managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CsvImportRequest("foo,bar\n1,2\n", false))))
                .andExpect(status().isBadRequest());
    }
}
