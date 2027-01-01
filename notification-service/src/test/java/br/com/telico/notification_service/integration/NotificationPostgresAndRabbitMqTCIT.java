package br.com.telico.notification_service.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import br.com.telico.notification_service.client.StudentServiceClient;
import br.com.telico.notification_service.messaging.EduTrackEventMessage;
import br.com.telico.notification_service.messaging.RabbitMQConfig;
import br.com.telico.notification_service.model.Notification;
import br.com.telico.notification_service.model.NotificationAudience;
import br.com.telico.notification_service.repository.NotificationRepository;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class NotificationPostgresAndRabbitMqTCIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(DockerImageName.parse("postgres:16"))
            .withDatabaseName("notification_tc_db")
            .withUsername("tc_user")
            .withPassword("tc_pass");

    @Container
    static final RabbitMQContainer RABBITMQ = new RabbitMQContainer(DockerImageName.parse("rabbitmq:3-management"));

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.show-sql", () -> "false");
        registry.add("spring.rabbitmq.host", RABBITMQ::getHost);
        registry.add("spring.rabbitmq.port", RABBITMQ::getAmqpPort);
        registry.add("spring.rabbitmq.username", RABBITMQ::getAdminUsername);
        registry.add("spring.rabbitmq.password", RABBITMQ::getAdminPassword);
        registry.add("spring.rabbitmq.listener.simple.auto-startup", () -> "true");
        registry.add("spring.rabbitmq.listener.simple.default-requeue-rejected", () -> "false");
        registry.add("spring.rabbitmq.listener.simple.retry.enabled", () -> "true");
        registry.add("spring.rabbitmq.listener.simple.retry.max-attempts", () -> "2");
        registry.add("spring.rabbitmq.listener.simple.retry.initial-interval", () -> "100ms");
        registry.add("app.jwt.secret", () -> "edutrack-dev-jwt-secret-change-in-production-min-32-bytes");
        registry.add("app.jwt.issuer", () -> "edutrack-identity-service");
    }

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentServiceClient studentServiceClient;

    @BeforeEach
    void setUp() {
        notificationRepository.deleteAll();
        when(studentServiceClient.getCurrentStudentId()).thenReturn(77L);
        // Drain any leftover messages from the DLQ before each test
        while (rabbitTemplate.receive("edutrack.notifications.dlq", 50) != null) {
            // drain
        }
    }

    @Test
    void consumesGradePublishedFromRealRabbitMqPersistsIdempotentlyToPostgresAndRoutesPoisonToDlq() throws Exception {
        String eventId = "evt-tc-" + UUID.randomUUID();
        EduTrackEventMessage event = new EduTrackEventMessage(
                eventId,
                RabbitMQConfig.ROUTING_GRADE_PUBLISHED,
                Instant.now(),
                77L,
                "Ana Testcontainers",
                "2026-TC77",
                "8th Grade",
                "A",
                12L,
                null,
                "EXAM",
                null,
                501L,
                "Prova RabbitMQ",
                new BigDecimal("9.50"),
                new BigDecimal("10.00"),
                1L,
                2L,
                3L,
                "PUBLISHED"
        );

        // 1. Publish grade.published to real RabbitMQ exchange
        rabbitTemplate.convertAndSend("edutrack.events", RabbitMQConfig.ROUTING_GRADE_PUBLISHED, event);

        // Wait up to 8s for asynchronous consumption and PostgreSQL persistence
        long deadline = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < deadline && notificationRepository.count() == 0) {
            Thread.sleep(100);
        }

        List<Notification> saved = notificationRepository.findAll();
        assertThat(saved).hasSize(1);
        assertThat(saved.get(0).getEventId()).isEqualTo(eventId);
        assertThat(saved.get(0).getAudience()).isEqualTo(NotificationAudience.STUDENT_AND_GUARDIAN);
        assertThat(saved.get(0).getStudentId()).isEqualTo(77L);

        // Verify student can read the persisted notification through the REST API
        String studentBearer = TestJwtFactory.bearer("77", "ana@edutrack.local", "Ana Testcontainers", "STUDENT", 77L);
        mockMvc.perform(get("/notifications")
                        .header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].eventId").value(eventId));

        // 2. Duplicate delivery with identical eventId must be ignored idempotently
        rabbitTemplate.convertAndSend("edutrack.events", RabbitMQConfig.ROUTING_GRADE_PUBLISHED, event);
        Thread.sleep(500);
        assertThat(notificationRepository.count()).isEqualTo(1);

        // 3. Poison message (invalid domain payload missing required studentId/gradeId) routes to DLQ after retry exhaustion
        String poisonEventId = "evt-poison-" + UUID.randomUUID();
        String poisonJson = """
                {
                  "eventId": "%s",
                  "eventType": "grade.published",
                  "status": "DRAFT"
                }
                """.formatted(poisonEventId);
        MessageProperties props = new MessageProperties();
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        Message poisonMessage = new Message(poisonJson.getBytes(StandardCharsets.UTF_8), props);
        rabbitTemplate.send("edutrack.events", RabbitMQConfig.ROUTING_GRADE_PUBLISHED, poisonMessage);

        Message dlqMessage = rabbitTemplate.receive("edutrack.notifications.dlq", 8000);
        assertThat(dlqMessage).isNotNull();
        String dlqBody = new String(dlqMessage.getBody(), StandardCharsets.UTF_8);
        assertThat(dlqBody).contains(poisonEventId);
        assertThat(notificationRepository.count()).isEqualTo(1);
    }
}
