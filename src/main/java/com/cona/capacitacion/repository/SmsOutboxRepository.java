package com.cona.capacitacion.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.cona.capacitacion.model.SmsOutbox;

@Repository
public interface SmsOutboxRepository extends JpaRepository<SmsOutbox, Long> {
}
