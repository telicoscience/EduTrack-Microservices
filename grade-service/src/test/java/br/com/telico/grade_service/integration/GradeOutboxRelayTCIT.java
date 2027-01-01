package br.com.telico.grade_service.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.telico.grade_service.client.ActivityServiceClient;
import br.com.telico.grade_service.client.ActivityServiceClient.ActivitySummary;
import br.com.telico.grade_service.client.StudentServiceClient;
import br.com.telico.grade_service.client.StudentServiceClient.StudentSummary;
import br.com.telico.grade_service.messaging.OutboxRelayWorker;
import br.com.telico.grade_service.model.OutboxEvent;
import br.com.telico.grade_service.model.OutboxEventStatus;
import br.com.telico.grade_service.repository.GradeHistoryRepository;
import br.com.telico.grade_service.repository.GradeRepository;
import br.com.telico.grade_service.repository.OutboxEventRepository;

/**
 * Verifies Task 28.5 (#89 / ADR 0006) Transactional Outbox end-to-end against real PostgreSQL 16
 * (Flyway V1 + V2 + ddl-auto=validate) and real RabbitMQ 3:
 * 1. Atomic outbox commit alongside grade persistence (zero phantom events on rollback).
 * 2. Durable survival through broker outage followed by zero-loss relay once RabbitMQ is reachable.
 * 3. Retention pruning of aged PUBLISHED outbox rows.
 */
@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class GradeOutboxRelayTCIT {

    private static final String TEST_QUEUE = "edutrack.outbox.tc.verify";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(DockerImageName.parse("postgres:16"))
            .withDatabaseName("grade_outbox_tc_db")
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
        registry.add("app.jwt.secret", () -> "edutrack-dev-jwt-secret-change-in-production-min-32-bytes");
        registry.add("app.jwt.issuer", () -> "edutrack-identity-service");
        registry.add("app.messaging.enabled", () -> "true");
        registry.add("app.messaging.outbox.enabled", () -> "true");
        // Disable background timer so test controls exact outage/recovery relay timing deterministically
        registry.add("app.messaging.outbox.relay-enabled", () -> "false");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OutboxEventRepository outboxRepository;

    @Autowired
    private GradeHistoryRepository historyRepository;

    @Autowired
    private GradeRepository gradeRepository;

    @Autowired
    private OutboxRelayWorker relayWorker;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private TopicExchange edutrackEventsExchange;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private StudentServiceClient studentServiceClient;

    @MockitoBean
    private ActivityServiceClient activityServiceClient;

    @BeforeEach
    void setUp() {
        outboxRepository.deleteAll();
        historyRepository.deleteAll();
        gradeRepository.deleteAll();

        RabbitAdmin admin = new RabbitAdmin(rabbitTemplate.getConnectionFactory());
        admin.declareExchange(edutrackEventsExchange);
        Queue queue = new Queue(TEST_QUEUE, false, false, false);
        admin.declareQueue(queue);
        Binding binding = BindingBuilder.bind(queue).to(edutrackEventsExchange).with("grade.published");
        admin.declareBinding(binding);
        while (rabbitTemplate.receive(TEST_QUEUE, 50) != null) {
            // drain
        }

        when(studentServiceClient.getStudent(1L)).thenReturn(
                new StudentSummary(1L, "Ana Outbox", "2026-OB01", "Active")
        );
        when(activityServiceClient.getActivity(10L)).thenReturn(
                new ActivitySummary(10L, "Prova Outbox", "EXAM", "PUBLISHED", 1L, 100L, 2026L,
                        new BigDecimal("10.00"), new BigDecimal("2.00"), LocalDate.of(2026, 5, 10))
        );
    }

    @Test
    void persistsOutboxAtomicallyRecoversFromBrokerOutageAndPrunesOldPublishedEvents() throws Exception {
        String manager = TestJwtFactory.managerBearer();

        // 1. Invalid write (score > maxScore) rolls back -> zero phantom outbox rows
        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 1,
                                  "activityId": 10,
                                  "score": 15.0,
                                  "status": "PUBLISHED"
                                }
                                """))
                .andExpect(status().isBadRequest());
        assertThat(outboxRepository.count()).isZero();

        // 2. Valid PUBLISHED grade persists atomically alongside grade.created + grade.published outbox rows
        mockMvc.perform(post("/grades")
                        .header(HttpHeaders.AUTHORIZATION, manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "studentId": 1,
                                  "activityId": 10,
                                  "score": 8.75,
                                  "status": "PUBLISHED",
                                  "reason": "Outbox verification"
                                }
                                """))
                .andExpect(status().isCreated());

        List<OutboxEvent> pendingRows = outboxRepository.findAll();
        assertThat(pendingRows).hasSize(2);
        assertThat(pendingRows).allMatch(r -> r.getStatus() == OutboxEventStatus.PENDING);

        OutboxEvent publishedRow = pendingRows.stream()
                .filter(r -> "grade.published".equals(r.getRoutingKey()))
                .findFirst()
                .orElseThrow();

        // 3. Simulate broker outage (relay worker with failing RabbitTemplate) -> row stays PENDING with backoff
        RabbitTemplate offlineTemplate = org.mockito.Mockito.mock(RabbitTemplate.class);
        org.mockito.Mockito.doThrow(new org.springframework.amqp.AmqpConnectException(new RuntimeException("Broker down")))
                .when(offlineTemplate)
                .convertAndSend(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(Object.class));

        OutboxRelayWorker offlineWorker = new OutboxRelayWorker(
                outboxRepository, offlineTemplate, objectMapper, "edutrack.events", true, true, 50, 5, 7
        );
        int sentWhileOffline = offlineWorker.relayPendingBatch(Instant.now());
        assertThat(sentWhileOffline).isZero();

        OutboxEvent afterFailure = outboxRepository.findById(publishedRow.getId()).orElseThrow();
        assertThat(afterFailure.getStatus()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(afterFailure.getAttempts()).isEqualTo(1);
        assertThat(afterFailure.getLastError()).contains("Broker down");

        // 4. Broker recovers -> real relayWorker delivers pending events to real RabbitMQ 3 with zero loss
        int sentAfterRecovery = relayWorker.relayPendingBatch(Instant.now().plusSeconds(10));
        assertThat(sentAfterRecovery).isEqualTo(2);
        assertThat(outboxRepository.countByStatus(OutboxEventStatus.PUBLISHED)).isEqualTo(2);
        assertThat(outboxRepository.countByStatus(OutboxEventStatus.PENDING)).isZero();

        Message received = rabbitTemplate.receive(TEST_QUEUE, 5000);
        assertThat(received).isNotNull();
        JsonNode json = objectMapper.readTree(received.getBody());
        assertThat(json.get("eventId").asText()).isEqualTo(publishedRow.getEventId());
        assertThat(json.get("eventType").asText()).isEqualTo("grade.published");
        assertThat(json.get("studentId").asLong()).isEqualTo(1L);
        assertThat(json.get("score").decimalValue()).isEqualByComparingTo("8.75");

        // 5. Retention cleanup removes aged PUBLISHED rows only
        OutboxEvent aged = outboxRepository.findById(publishedRow.getId()).orElseThrow();
        aged.setPublishedAt(Instant.now().minus(Duration.ofDays(10)));
        outboxRepository.save(aged);

        long purged = relayWorker.purgeOldPublishedEvents();
        assertThat(purged).isEqualTo(1);
        assertThat(outboxRepository.count()).isEqualTo(1);
    }
}
