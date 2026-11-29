package com.clinic.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.clinic.model.VaccinationRecord;

public interface VaccinationRecordRepository extends JpaRepository<VaccinationRecord, Long> {

    // JOIN FETCH loads the vaccine in the same query (no N+1 lazy loads while building DTOs)
    @Query("select r from VaccinationRecord r join fetch r.vaccine "
            + "where r.pet.id = :petId order by r.dateGiven asc, r.doseNumber asc")
    List<VaccinationRecord> findHistoryByPetId(@Param("petId") Long petId);

    // Week 14: used by the pet delete policy (a pet with vaccination history cannot be deleted)
    long countByPetId(Long petId);

    // Week 14: the server, not the client, decides the next dose number (0 when there is no record yet)
    @Query("select coalesce(max(r.doseNumber), 0) from VaccinationRecord r "
            + "where r.pet.id = :petId and r.vaccine.id = :vaccineId")
    Integer findMaxDoseNumber(@Param("petId") Long petId, @Param("vaccineId") Long vaccineId);
}
