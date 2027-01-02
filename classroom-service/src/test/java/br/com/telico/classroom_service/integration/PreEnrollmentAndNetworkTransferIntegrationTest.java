package br.com.telico.classroom_service.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.EnrollmentStatus;
import br.com.telico.classroom_service.repository.AcademicPeriodRepository;
import br.com.telico.classroom_service.repository.AttendanceSessionRepository;
import br.com.telico.classroom_service.repository.ClassDiaryClosureRepository;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.LessonJournalRepository;
import br.com.telico.classroom_service.repository.PreEnrollmentRequestRepository;
import br.com.telico.classroom_service.repository.SchoolCalendarEventRepository;
import br.com.telico.classroom_service.repository.SubjectRepository;
import br.com.telico.classroom_service.repository.TeacherRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;
import br.com.telico.classroom_service.repository.TeachingPlanRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PreEnrollmentAndNetworkTransferIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PreEnrollmentRequestRepository preEnrollmentRepository;
    @Autowired private ClassDiaryClosureRepository closureRepository;
    @Autowired private TeachingPlanRepository planRepository;
    @Autowired private LessonJournalRepository journalRepository;
    @Autowired private AttendanceSessionRepository attendanceSessionRepository;
    @Autowired private SchoolCalendarEventRepository calendarEventRepository;
    @Autowired private EnrollmentRepository enrollmentRepository;
    @Autowired private TeachingAssignmentRepository assignmentRepository;
    @Autowired private TeacherRepository teacherRepository;
    @Autowired private ClassroomRepository classroomRepository;
    @Autowired private SubjectRepository subjectRepository;
    @Autowired private AcademicPeriodRepository academicPeriodRepository;

    private Classroom northClass;
    private Classroom southClass;
    private Classroom nextYearClass;
    private AcademicPeriod period2026;
    private AcademicPeriod period2027;

    @BeforeEach
    void setUp() {
        preEnrollmentRepository.deleteAll();
        closureRepository.deleteAll();
        planRepository.deleteAll();
        journalRepository.deleteAll();
        attendanceSessionRepository.deleteAll();
        calendarEventRepository.deleteAll();
        enrollmentRepository.deleteAll();
        assignmentRepository.deleteAll();
        teacherRepository.deleteAll();
        classroomRepository.deleteAll();
        subjectRepository.deleteAll();
        academicPeriodRepository.deleteAll();

        Classroom c1 = new Classroom(null, "8A", "8th Grade", 2026, "Morning", 1);
        c1.setSchoolCode("EM-NORTE");
        northClass = classroomRepository.save(c1);

        Classroom c2 = new Classroom(null, "8B", "8th Grade", 2026, "Afternoon", 2);
        c2.setSchoolCode("EM-SUL");
        southClass = classroomRepository.save(c2);

        Classroom c3 = new Classroom(null, "9A", "9th Grade", 2027, "Morning", 5);
        c3.setSchoolCode("EM-SUL");
        nextYearClass = classroomRepository.save(c3);

        period2026 = academicPeriodRepository.save(new AcademicPeriod(
                null, "2026-Y", "2026 Year", 2026, AcademicPeriodType.SEMESTER,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 12, 18), AcademicPeriodStatus.ACTIVE, "EM-NORTE"));
        period2027 = academicPeriodRepository.save(new AcademicPeriod(
                null, "2027-Y", "2027 Year", 2027, AcademicPeriodType.SEMESTER,
                LocalDate.of(2027, 2, 1), LocalDate.of(2027, 12, 18), AcademicPeriodStatus.ACTIVE, "EM-SUL"));
    }

    @Test
    void supportsWaitlistAllocationCapacityGuardNetworkTransferAndBatchReenrollment() throws Exception {
        String manager = TestJwtFactory.managerBearer();
        String guardian = TestJwtFactory.bearer("401", "g@edutrack.local", "Guardian", "GUARDIAN", 40L);

        // 1. Guardian submits two pre-enrollments -> waitlist positions 1 and 2
        MvcResult pre1 = mockMvc.perform(post("/enrollments/pre-enrollments")
                        .header(HttpHeaders.AUTHORIZATION, guardian)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 1001,
                                  "applicantName": "Student One",
                                  "preferredSchoolCode": "EM-NORTE",
                                  "secondarySchoolCode": "EM-SUL",
                                  "desiredGrade": "8th Grade",
                                  "academicPeriodId": %d
                                }
                                """.formatted(period2026.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.waitlistPosition").value(1))
                .andReturn();
        JsonNode p1Node = objectMapper.readTree(pre1.getResponse().getContentAsString());
        long pre1Id = p1Node.get("id").asLong();
        String proto1 = p1Node.get("protocolCode").asText();

        MvcResult pre2 = mockMvc.perform(post("/enrollments/pre-enrollments")
                        .header(HttpHeaders.AUTHORIZATION, guardian)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 1002,
                                  "applicantName": "Student Two",
                                  "preferredSchoolCode": "EM-NORTE",
                                  "desiredGrade": "8th Grade",
                                  "academicPeriodId": %d
                                }
                                """.formatted(period2026.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.waitlistPosition").value(2))
                .andReturn();
        long pre2Id = objectMapper.readTree(pre2.getResponse().getContentAsString()).get("id").asLong();

        // Track protocol
        mockMvc.perform(get("/enrollments/pre-enrollments/" + proto1)
                        .header(HttpHeaders.AUTHORIZATION, guardian))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITLISTED"));

        // 2. Manager allocates pre1 into northClass (capacity=1); second allocation into same class rejected (400)
        MvcResult alloc1 = mockMvc.perform(post("/enrollments/pre-enrollments/" + pre1Id + "/allocate")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetClassroomId\":" + northClass.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ALLOCATED"))
                .andReturn();
        long activeEnrollmentId = objectMapper.readTree(alloc1.getResponse().getContentAsString()).get("allocatedEnrollmentId").asLong();

        mockMvc.perform(post("/enrollments/pre-enrollments/" + pre2Id + "/allocate")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetClassroomId\":" + northClass.getId() + "}"))
                .andExpect(status().isBadRequest());

        // Seat availability reflects 0 available in EM-NORTE
        mockMvc.perform(get("/enrollments/seats")
                        .param("schoolCode", "EM-NORTE")
                        .param("academicPeriodId", String.valueOf(period2026.getId()))
                        .header(HttpHeaders.AUTHORIZATION, manager))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAvailable").value(0));

        // 3. Inter-school network transfer EM-NORTE -> EM-SUL preserves origin as TRANSFERRED
        mockMvc.perform(post("/enrollments/" + activeEnrollmentId + "/network-transfer")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetClassroomId\":" + southClass.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fromSchoolCode").value("EM-NORTE"))
                .andExpect(jsonPath("$.toSchoolCode").value("EM-SUL"));

        assertThat(enrollmentRepository.findById(activeEnrollmentId).orElseThrow().getStatus())
                .isEqualTo(EnrollmentStatus.TRANSFERRED);

        // 4. Batch re-enrollment preview (0 writes) -> apply into 2027
        String batchBody = """
                {
                  "sourceClassroomId": %d,
                  "sourcePeriodId": %d,
                  "targetClassroomId": %d,
                  "targetPeriodId": %d
                }
                """.formatted(southClass.getId(), period2026.getId(), nextYearClass.getId(), period2027.getId());

        mockMvc.perform(post("/enrollments/batch-reenroll/preview")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batchBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dryRun").value(true))
                .andExpect(jsonPath("$.eligibleCount").value(1))
                .andExpect(jsonPath("$.enrolledCount").value(0));

        mockMvc.perform(post("/enrollments/batch-reenroll/apply")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batchBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.enrolledCount").value(1));
    }
}
