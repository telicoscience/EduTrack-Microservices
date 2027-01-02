package br.com.telico.notification_service.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String ROUTING_STUDENT_CREATED = "student.created";
    public static final String ROUTING_ACTIVITY_CREATED = "activity.created";
    public static final String ROUTING_GRADE_CREATED = "grade.created";
    public static final String ROUTING_GRADE_PUBLISHED = "grade.published";
    public static final String ROUTING_ATTENDANCE_ABSENT = "attendance.absent";

    @Bean
    public TopicExchange edutrackEventsExchange(
            @Value("${app.messaging.exchange:edutrack.events}") String exchangeName
    ) {
        return new TopicExchange(exchangeName, true, false);
    }

    @Bean
    public DirectExchange edutrackDeadLetterExchange(
            @Value("${app.messaging.dlx:edutrack.dlx}") String dlxName
    ) {
        return new DirectExchange(dlxName, true, false);
    }

    @Bean
    public Queue notificationsDeadLetterQueue(
            @Value("${app.messaging.dlq:edutrack.notifications.dlq}") String dlqName
    ) {
        return QueueBuilder.durable(dlqName).build();
    }

    @Bean
    public Binding notificationsDeadLetterBinding(
            Queue notificationsDeadLetterQueue,
            DirectExchange edutrackDeadLetterExchange,
            @Value("${app.messaging.dlq:edutrack.notifications.dlq}") String dlqRoutingKey
    ) {
        return BindingBuilder.bind(notificationsDeadLetterQueue)
                .to(edutrackDeadLetterExchange)
                .with(dlqRoutingKey);
    }

    @Bean
    public Queue notificationsQueue(
            @Value("${app.messaging.queue:edutrack.notifications.queue}") String queueName,
            @Value("${app.messaging.dlx:edutrack.dlx}") String dlxName,
            @Value("${app.messaging.dlq:edutrack.notifications.dlq}") String dlqRoutingKey
    ) {
        return QueueBuilder.durable(queueName)
                .deadLetterExchange(dlxName)
                .deadLetterRoutingKey(dlqRoutingKey)
                .build();
    }

    @Bean
    public Binding studentCreatedBinding(Queue notificationsQueue, TopicExchange edutrackEventsExchange) {
        return BindingBuilder.bind(notificationsQueue)
                .to(edutrackEventsExchange)
                .with(ROUTING_STUDENT_CREATED);
    }

    @Bean
    public Binding activityCreatedBinding(Queue notificationsQueue, TopicExchange edutrackEventsExchange) {
        return BindingBuilder.bind(notificationsQueue)
                .to(edutrackEventsExchange)
                .with(ROUTING_ACTIVITY_CREATED);
    }

    @Bean
    public Binding gradeCreatedBinding(Queue notificationsQueue, TopicExchange edutrackEventsExchange) {
        return BindingBuilder.bind(notificationsQueue)
                .to(edutrackEventsExchange)
                .with(ROUTING_GRADE_CREATED);
    }

    @Bean
    public Binding gradePublishedBinding(Queue notificationsQueue, TopicExchange edutrackEventsExchange) {
        return BindingBuilder.bind(notificationsQueue)
                .to(edutrackEventsExchange)
                .with(ROUTING_GRADE_PUBLISHED);
    }

    @Bean
    public Binding attendanceAbsentBinding(Queue notificationsQueue, TopicExchange edutrackEventsExchange) {
        return BindingBuilder.bind(notificationsQueue)
                .to(edutrackEventsExchange)
                .with(ROUTING_ATTENDANCE_ABSENT);
    }

    @Bean
    public MessageConverter jacksonMessageConverter() {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
        // Decouples consumer from producer package names (__TypeId__ header) by inferring the target listener parameter type
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }
}
