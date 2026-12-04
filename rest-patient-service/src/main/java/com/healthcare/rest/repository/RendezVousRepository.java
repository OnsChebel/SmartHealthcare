package com.healthcare.rest.repository;

import com.healthcare.rest.entity.RendezVous;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RendezVousRepository extends JpaRepository<RendezVous, String> {
    List<RendezVous> findByPatientIdOrderByDateHeureAsc(String patientId);
}
