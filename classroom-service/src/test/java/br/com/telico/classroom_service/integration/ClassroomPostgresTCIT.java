package br.com.telico.classroom_service.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import br.com.telico.classroom_service.client.StudentServiceClient;
import br.com.telico.classroom_service.exception.ExternalServiceUnavailableException;
import br.com.telico.classroom_service.model.AcademicPeriod;
import br.com.telico.classroom_service.model.AcademicPeriodStatus;
import br.com.telico.classroom_service.model.AcademicPeriodType;
import br.com.telico.classroom_service.model.Classroom;
import br.com.telico.classroom_service.model.Subject;
import br.com.telico.classroom_service.model.Teacher;
import br.com.telico.classroom_service.model.TeachingAssignment;
import br.com.telico.classroom_service.model.TeachingAssignmentStatus;
import br.com.telico.classroom_service.repository.AcademicPeriodRepository;
import br.com.telico.classroom_service.repository.AttendanceSessionRepository;
import br.com.telico.classroom_service.repository.ClassroomRepository;
import br.com.telico.classroom_service.repository.EnrollmentRepository;
import br.com.telico.classroom_service.repository.SubjectRepository;
import br.com.telico.classroom_service.repository.TeacherRepository;
import br.com.telico.classroom_service.repository.TeachingAssignmentRepository;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class ClassroomPostgresTCIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(DockerImageName.parse("postgres:16"))
            .withDatabaseName("classroom_tc_db")
            .withUsername("tc_user")
            .withPassword("tc_pass");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.show-sql", () -> "false");
        registry.add("app.jwt.secret", () -> "edutrack-dev-jwt-secret-change-in-production-min-32-bytes");
        registry.add("app.jwt.issuer", () -> "edutrack-identity-service");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private TeachingAssignmentRepository teachingAssignmentRepository;

    @Autowired
    private ClassroomRepository classroomRepository;

    @Autowired
    private AcademicPeriodRepository academicPeriodRepository;

    @Autowired
    private AttendanceSessionRepository attendanceSessionRepository;

    @Autowired
    private SubjectRepository subjectRepository;

    @Autowired
    private TeacherRepository teacherRepository;

    @MockitoBean
    private StudentServiceClient studentServiceClient;

    private Classroom classroomA;
    private Classroom classroomB;
    private AcademicPeriod period;

    @BeforeEach
    void setUp() {
        attendanceSessionRepository.deleteAll();
        enrollmentRepository.deleteAll();
        teachingAssignmentRepository.deleteAll();
        classroomRepository.deleteAll();
        subjectRepository.deleteAll();
        teacherRepository.deleteAll();
        academicPeriodRepository.deleteAll();

        classroomA = classroomRepository.save(new Classroom(null, "A", "9th Grade", 2026, "Morning", 1));
        classroomB = classroomRepository.save(new Classroom(null, "B", "9th Grade", 2026, "Afternoon", 30));
        period = academicPeriodRepository.save(new AcademicPeriod(
                null, "2026-PG-TC", "Postgres TC Period 2026", 2026, AcademicPeriodType.ANNUAL,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 12, 15), AcademicPeriodStatus.ACTIVE, "SCH-01"
        ));
    }

    @Test
    void enforcesConcurrentEnrollmentUniquenessOnRealPostgres16() throws Exception {
        doNothing().when(studentServiceClient).verifyStudentExists(anyLong());

        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final Long targetClassroom = (i % 2 == 0) ? classroomA.getId() : classroomB.getId();
            Callable<Integer> task = () -> {
                gate.await();
                MvcResult res = mockMvc.perform(post("/enrollments")
                                .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "studentId": 501,
                                          "classroomId": %d,
                                          "academicPeriodId": %d
                                        }
                                        """.formatted(targetClassroom, period.getId())))
                        .andReturn();
                return res.getResponse().getStatus();
            };
            futures.add(pool.submit(task));
        }

        gate.countDown();
        long createdCount = 0;
        long conflictCount = 0;
        for (Future<Integer> future : futures) {
            int code = future.get();
            if (code == 201) createdCount++;
            else if (code == 409) conflictCount++;
        }
        pool.shutdown();

        assertThat(createdCount).isEqualTo(1);
        assertThat(conflictCount).isEqualTo(threads - 1);
        assertThat(enrollmentRepository.count()).isEqualTo(1);
    }

    @Test
    void returns503AndRollsBackZeroRowsWhenStudentServiceIsUnavailable() throws Exception {
        doThrow(new ExternalServiceUnavailableException("student-service unreachable"))
                .when(studentServiceClient).verifyStudentExists(999L);

        mockMvc.perform(post("/enrollments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 999,
                                  "classroomId": %d,
                                  "academicPeriodId": %d
                                }
                                """.formatted(classroomB.getId(), period.getId())))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));

        assertThat(enrollmentRepository.count()).isZero();
    }

    @Test
    void enforcesClassroomCapacityWithoutOverbookingUnderConcurrentPostgresWrites() throws Exception {
        doNothing().when(studentServiceClient).verifyStudentExists(anyLong());

        Classroom tightRoom = classroomRepository.save(new Classroom(null, "C", "9th Grade", 2026, "Morning", 2));
        int racers = 5;
        ExecutorService pool = Executors.newFixedThreadPool(racers);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < racers; i++) {
            final long studentId = 700L + i;
            futures.add(pool.submit(() -> {
                gate.await();
                MvcResult res = mockMvc.perform(post("/enrollments")
                                .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "studentId": %d,
                                          "classroomId": %d,
                                          "academicPeriodId": %d
                                        }
                                        """.formatted(studentId, tightRoom.getId(), period.getId())))
                        .andReturn();
                return res.getResponse().getStatus();
            }));
        }

        gate.countDown();
        int created = 0;
        int rejected = 0;
        for (Future<Integer> f : futures) {
            int code = f.get();
            if (code == 201) created++;
            else if (code == 400 || code == 409) rejected++;
        }
        pool.shutdown();

        assertThat(created).isEqualTo(2);
        assertThat(rejected).isEqualTo(racers - 2);
        assertThat(enrollmentRepository.count()).isEqualTo(2);
    }

    @Test
    void preventsDuplicateDailyAttendanceUnderConcurrencyAndBlocksClosedPeriodMutations() throws Exception {
        doNothing().when(studentServiceClient).verifyStudentExists(anyLong());

        Subject math = subjectRepository.save(new Subject(null, "MAT-TC", "Matemática", null, 80, true));
        Teacher teacher = teacherRepository.save(new Teacher(
                null, "PROF-TC-01", "Docente PG", "docente-pg@edutrack.local", "Matemática", null, true
        ));
        TeachingAssignment assignment = new TeachingAssignment(
                null, teacher, classroomB, math, period, 4,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 12, 15), TeachingAssignmentStatus.ACTIVE
        );
        assignment.setActiveAssignmentKey(TeachingAssignment.buildActiveKey(
                teacher.getId(), classroomB.getId(), math.getId(), period.getId()
        ));
        assignment = teachingAssignmentRepository.save(assignment);

        // Enroll synthetic student 801
        mockMvc.perform(post("/enrollments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 801,
                                  "classroomId": %d,
                                  "academicPeriodId": %d
                                }
                                """.formatted(classroomB.getId(), period.getId())))
                .andExpect(status().isCreated());

        // 4 concurrent PUT /daily on the same (assignmentId, attendanceDate) must never create duplicate sessions
        final Long assignmentId = assignment.getId();
        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch gate = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                gate.await();
                MvcResult res = mockMvc.perform(put("/attendance/assignments/{id}/daily", assignmentId)
                                .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "attendanceDate": "2026-03-12",
                                          "teachingPeriods": 2,
                                          "entries": [
                                            { "studentId": 801, "status": "PRESENT" }
                                          ]
                                        }
                                        """))
                        .andReturn();
                return res.getResponse().getStatus();
            }));
        }

        gate.countDown();
        int okCount = 0;
        for (Future<Integer> f : futures) {
            int status = f.get();
            assertThat(status).isIn(200, 409);
            if (status == 200) okCount++;
        }
        pool.shutdown();

        assertThat(okCount).isGreaterThanOrEqualTo(1);
        assertThat(attendanceSessionRepository.count()).isEqualTo(1);

        // Closing the academic period blocks both new enrollments and attendance edits
        mockMvc.perform(patch("/academic-periods/{id}/status", period.getId())
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/enrollments")
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 802,
                                  "classroomId": %d,
                                  "academicPeriodId": %d
                                }
                                """.formatted(classroomB.getId(), period.getId())))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/attendance/assignments/{id}/daily", assignmentId)
                        .header(HttpHeaders.AUTHORIZATION, TestJwtFactory.managerBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "attendanceDate": "2026-03-13",
                                  "teachingPeriods": 2,
                                  "entries": [
                                    { "studentId": 801, "status": "ABSENT" }
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest());
    }
}
