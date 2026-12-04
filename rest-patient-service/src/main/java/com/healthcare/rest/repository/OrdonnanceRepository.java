package com.healthcare.rest.repository;

import com.healthcare.rest.entity.Ordonnance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrdonnanceRepository extends JpaRepository<Ordonnance, String> {
    List<Ordonnance> findByPatientIdOrderByDateEmissionDesc(String patientId);
}
