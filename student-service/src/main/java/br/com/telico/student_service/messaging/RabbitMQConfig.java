package br.com.telico.student_service.messaging;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    @Bean
    public TopicExchange edutrackEventsExchange(
            @Value("${app.messaging.exchange:edutrack.events}") String exchangeName
    ) {
        // durable = true (sobrevive a restart do RabbitMQ), autoDelete = false
        return new TopicExchange(exchangeName, true, false);
    }
    @Bean
    public MessageConverter jacksonMessageConverter() {
        // Serializa eventos em JSON legível em vez de binário Java
        return new Jackson2JsonMessageConverter();
    }
    
}
