package com.clinic.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.clinic.model.Pet;

public interface PetRepository extends JpaRepository<Pet, Long> {

    boolean existsByMicroChipNumber(String microChipNumber);

    boolean existsByMicroChipNumberAndIdNot(String microChipNumber, Long id);

    // MySQL default collation compares strings case-insensitively, so friendly duplicate checks match it.
    boolean existsByMicroChipNumberIgnoreCase(String microChipNumber);

    boolean existsByMicroChipNumberIgnoreCaseAndIdNot(String microChipNumber, Long id);

    // Filter used by GET /api/pets?species=...
    Page<Pet> findBySpeciesIgnoreCase(String species, Pageable pageable);

    // Week 14: used by the owner delete policy (an owner that still has pets cannot be deleted)
    long countByOwnerId(Long ownerId);
}
