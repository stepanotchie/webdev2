package com.clinic.service;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.clinic.dto.request.CreatePetRequest;
import com.clinic.dto.request.PatchPetRequest;
import com.clinic.dto.request.UpdatePetRequest;
import com.clinic.dto.response.PetDTO;
import com.clinic.exception.ConflictException;
import com.clinic.exception.DuplicateResourceException;
import com.clinic.exception.InvalidRequestException;
import com.clinic.exception.ResourceNotFoundException;
import com.clinic.model.AppUser;
import com.clinic.model.Pet;
import com.clinic.repository.AppUserRepository;
import com.clinic.repository.PetRepository;
import com.clinic.repository.VaccinationRecordRepository;

@Service
@Transactional
public class PetService {

    // Only these fields may be used for sorting (prevents a 500 from an unknown field name)
    private static final List<String> SORT_FIELDS = List.of("id", "name", "species", "microChipNumber");

    private final PetRepository petRepository;
    private final AppUserRepository appUserRepository;
    private final VaccinationRecordRepository recordRepository;

    public PetService(PetRepository petRepository, AppUserRepository appUserRepository,
            VaccinationRecordRepository recordRepository) {
        this.petRepository = petRepository;
        this.appUserRepository = appUserRepository;
        this.recordRepository = recordRepository;
    }

    public PetDTO toDTO(Pet pet) {
        return new PetDTO(
                pet.getId(),
                pet.getName(),
                pet.getSpecies(),
                pet.getMicroChipNumber(),
                pet.getOwner().getId(),
                pet.getContactEmail());
    }

    @Transactional(readOnly = true)
    public Page<PetDTO> findAll(Optional<String> species, int page, int size, String sort, String direction) {
        // Supports both ?sort=name&direction=desc and ?sort=name,desc
        String sortField = sort;
        String sortDir = direction;
        if (sort.contains(",")) {
            String[] parts = sort.split(",");
            sortField = parts[0].trim();
            if (parts.length > 1) {
                sortDir = parts[1].trim();
            }
        }
        if (!SORT_FIELDS.contains(sortField)) {
            throw new InvalidRequestException("Invalid sort field '" + sortField + "'. Allowed: " + SORT_FIELDS);
        }
        if (!sortDir.equalsIgnoreCase("asc") && !sortDir.equalsIgnoreCase("desc")) {
            throw new InvalidRequestException("Invalid direction '" + sortDir + "'. Use 'asc' or 'desc'");
        }

        Sort sorting = sortDir.equalsIgnoreCase("asc")
                ? Sort.by(sortField).ascending()
                : Sort.by(sortField).descending();
        Pageable pageable = PageRequest.of(page, size, sorting);

        if (species.isPresent() && !species.get().isBlank()) {
            return petRepository.findBySpeciesIgnoreCase(species.get(), pageable).map(this::toDTO);
        }
        return petRepository.findAll(pageable).map(this::toDTO);
    }

    @Transactional(readOnly = true)
    public PetDTO findById(Long id) {
        return toDTO(getPet(id));
    }

    @PreAuthorize("hasRole('MANAGER')")
    public PetDTO create(CreatePetRequest request) {
        String name = normalizeRequiredText(request.getName(), "Name", 2, 100);
        String species = normalizeRequiredText(request.getSpecies(), "Species", 1, 50);
        String microChip = normalizeRequiredText(request.getMicroChipNumber(), "Microchip number", 1, 50);
        String contactEmail = normalizeOptionalEmail(request.getContactEmail());

        AppUser owner = findOwner(request.getOwnerId());
        if (petRepository.existsByMicroChipNumberIgnoreCase(microChip)) {
            throw new DuplicateResourceException(duplicateMessage(microChip));
        }
        Pet pet = new Pet(name, species, microChip);
        pet.setContactEmail(contactEmail);
        owner.addPet(pet);
        return toDTO(petRepository.save(pet));
    }

    @PreAuthorize("hasRole('MANAGER')")
    public PetDTO update(Long id, UpdatePetRequest request) {
        String name = normalizeRequiredText(request.getName(), "Name", 2, 100);
        String species = normalizeRequiredText(request.getSpecies(), "Species", 1, 50);
        String microChip = normalizeRequiredText(request.getMicroChipNumber(), "Microchip number", 1, 50);
        String contactEmail = normalizeOptionalEmail(request.getContactEmail());

        Pet pet = getPet(id);
        ensureMicroChipAvailable(microChip, id);
        AppUser newOwner = findOwner(request.getOwnerId());
        pet.setName(name);
        pet.setSpecies(species);
        pet.setMicroChipNumber(microChip);
        pet.setContactEmail(contactEmail);
        moveToOwner(pet, newOwner);
        return toDTO(petRepository.save(pet));
    }

    @PreAuthorize("hasRole('MANAGER')")
    public PetDTO patch(Long id, PatchPetRequest request) {
        Pet pet = getPet(id);
        String microChip = request.getMicroChipNumber() != null
                ? normalizeRequiredText(request.getMicroChipNumber(), "Microchip number", 1, 50)
                : null;
        ensureMicroChipAvailable(microChip, id);
        AppUser newOwner = request.getOwnerId() != null ? findOwner(request.getOwnerId()) : null;
        if (request.getName() != null) {
            pet.setName(normalizeRequiredText(request.getName(), "Name", 2, 100));
        }
        if (request.getSpecies() != null) {
            pet.setSpecies(normalizeRequiredText(request.getSpecies(), "Species", 1, 50));
        }
        if (microChip != null) {
            pet.setMicroChipNumber(microChip);
        }
        if (request.getContactEmail() != null) {
            pet.setContactEmail(normalizeOptionalEmail(request.getContactEmail()));
        }
        if (newOwner != null) {
            moveToOwner(pet, newOwner);
        }
        return toDTO(petRepository.save(pet));
    }

    /**
     * DELETE POLICY (documented in docs/week14/lecture.md): a pet that has vaccination records is NOT deleted,
     * because those records are medical history. The caller gets 409. A pet without records is deleted (204).
     * The database enforces the same rule with fk_vr_pet ... ON DELETE RESTRICT.
     */
    @PreAuthorize("hasRole('MANAGER')")
    public void delete(Long id) {
        Pet pet = getPet(id);
        long records = recordRepository.countByPetId(id);
        if (records > 0) {
            throw new ConflictException("Pet '" + pet.getName() + "' (ID " + id + ") has " + records
                    + " vaccination record(s) and cannot be deleted. Vaccination history is kept as medical history.");
        }
        pet.getOwner().getPets().remove(pet);
        petRepository.delete(pet);
    }

    private Pet getPet(Long id) {
        return petRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pet not found with id: " + id));
    }

    private AppUser findOwner(Long ownerId) {
        return appUserRepository.findById(ownerId)
                .orElseThrow(() -> new InvalidRequestException("Owner with id " + ownerId + " does not exist"));
    }

    private void moveToOwner(Pet pet, AppUser newOwner) {
        if (!pet.getOwner().getId().equals(newOwner.getId())) {
            pet.getOwner().removePet(pet);
            newOwner.addPet(pet);
        }
    }

    private void ensureMicroChipAvailable(String microChipNumber, Long id) {
        if (microChipNumber != null && petRepository.existsByMicroChipNumberIgnoreCaseAndIdNot(microChipNumber, id)) {
            throw new DuplicateResourceException(duplicateMessage(microChipNumber));
        }
    }

    private String normalizeRequiredText(String raw, String fieldLabel, int minLen, int maxLen) {
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.length() < minLen || trimmed.length() > maxLen) {
            throw new InvalidRequestException(
                    fieldLabel + " must be between " + minLen + " and " + maxLen + " characters");
        }
        return trimmed;
    }

    private String normalizeOptionalEmail(String rawEmail) {
        if (rawEmail == null) {
            return null;
        }
        String trimmed = rawEmail.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String duplicateMessage(String microChipNumber) {
        return "A pet with microchip number " + microChipNumber + " already exists";
    }
}
