package br.com.telico.classroom_service.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.telico.classroom_service.model.SchoolCalendarEvent;

public interface SchoolCalendarEventRepository extends JpaRepository<SchoolCalendarEvent, Long> {

    boolean existsByActiveScopeKey(String activeScopeKey);

    boolean existsByActiveReplacesKey(String activeReplacesKey);

    List<SchoolCalendarEvent> findAllByOrderByEventDateAscIdAsc();
}
