package br.com.telico.classroom_service.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.classroom_service.model.TransportBoardingEvent;

public interface TransportBoardingEventRepository extends JpaRepository<TransportBoardingEvent, Long> {
    Optional<TransportBoardingEvent> findByIdempotencyKey(String idempotencyKey);
    List<TransportBoardingEvent> findByServiceDate(LocalDate serviceDate);
    List<TransportBoardingEvent> findByServiceDateAndEventStatus(LocalDate serviceDate, String eventStatus);
}
