package com.clinic.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.clinic.model.Vaccine;

import jakarta.persistence.LockModeType;

public interface VaccineRepository extends JpaRepository<Vaccine, Long> {

    /**
     * Week 14 concurrency protection: SELECT ... FOR UPDATE. The vaccine row stays locked until the calling
     * transaction commits or rolls back, so two vaccinations of the same vaccine cannot both read the same
     * stock value and both decrement it (lost update).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vaccine v where v.id = :id")
    Optional<Vaccine> findByIdForUpdate(@Param("id") Long id);
}
