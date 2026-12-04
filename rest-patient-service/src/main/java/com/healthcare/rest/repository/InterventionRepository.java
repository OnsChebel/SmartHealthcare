package com.healthcare.rest.repository;

import com.healthcare.rest.entity.Intervention;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface InterventionRepository extends JpaRepository<Intervention, String> {
    List<Intervention> findByPatientIdOrderByDateCreationDesc(String patientId);
    List<Intervention> findAllByOrderByDateCreationDesc();

    /** Intervention déjà ouverte pour ce patient (même statut) depuis l'instant donné. */
    Optional<Intervention> findFirstByPatientIdAndStatutAndDateCreationAfterOrderByDateCreationDesc(
            String patientId, String statut, LocalDateTime depuis);
}
