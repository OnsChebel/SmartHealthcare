package com.healthcare.rest.repository;

import com.healthcare.rest.entity.Creneau;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CreneauRepository extends JpaRepository<Creneau, String> {
    List<Creneau> findByDisponibleTrueOrderByDateHeureAsc();
    List<Creneau> findByDisponibleTrueAndSpecialiteIgnoreCaseOrderByDateHeureAsc(String specialite);
}
