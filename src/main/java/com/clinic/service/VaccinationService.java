package com.clinic.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.clinic.dto.request.CreateVaccinationRequest;
import com.clinic.dto.response.VaccinationRecordDTO;
import com.clinic.dto.response.VaccinationResultDTO;
import com.clinic.exception.ConflictException;
import com.clinic.exception.ResourceNotFoundException;
import com.clinic.model.Pet;
import com.clinic.model.VaccinationRecord;
import com.clinic.model.Vaccine;
import com.clinic.repository.PetRepository;
import com.clinic.repository.VaccinationRecordRepository;
import com.clinic.repository.VaccineRepository;

@Service
@Transactional(readOnly = true)
public class VaccinationService {

    private static final VaccinationPostWriteHook NO_OP_HOOK = () -> {
    };

    private final VaccinationRecordRepository recordRepository;
    private final PetRepository petRepository;
    private final VaccineRepository vaccineRepository;
    private final VaccinationPostWriteHook postWriteHook;

    public VaccinationService(VaccinationRecordRepository recordRepository, PetRepository petRepository,
            VaccineRepository vaccineRepository) {
        this(recordRepository, petRepository, vaccineRepository, NO_OP_HOOK);
    }

    @Autowired
    public VaccinationService(VaccinationRecordRepository recordRepository, PetRepository petRepository,
            VaccineRepository vaccineRepository, ObjectProvider<VaccinationPostWriteHook> hookProvider) {
        this(recordRepository, petRepository, vaccineRepository, hookProvider.getIfAvailable(() -> NO_OP_HOOK));
    }

    VaccinationService(VaccinationRecordRepository recordRepository, PetRepository petRepository,
            VaccineRepository vaccineRepository, VaccinationPostWriteHook postWriteHook) {
        this.recordRepository = recordRepository;
        this.petRepository = petRepository;
        this.vaccineRepository = vaccineRepository;
        this.postWriteHook = postWriteHook != null ? postWriteHook : NO_OP_HOOK;
    }

    /**
     * Vaccination history of one pet. An unknown pet is a 404; a pet with no
     * records is an empty list (200).
     */
    public List<VaccinationRecordDTO> findByPet(Long petId) {
        if (!petRepository.existsById(petId)) {
            throw new ResourceNotFoundException("Pet not found with id: " + petId);
        }
        return recordRepository.findHistoryByPetId(petId).stream()
                .map(r -> toDTO(r, petId, r.getVaccine()))
                .toList();
    }

    /**
     * THE BUSINESS WORKFLOW: give one dose of a vaccine to a pet.
     *
     * It changes TWO related tables inside ONE database transaction:
     * write 1: vaccine.stock_doses = stock_doses - 1 (UPDATE)
     * write 2: a new vaccination_record row (INSERT)
     * Either both are committed or neither is. Any RuntimeException thrown from
     * this method (a business conflict, a constraint violation, or a test post-write hook)
     * makes Spring roll the whole transaction back. The frontend calls ONE endpoint and
     * never orchestrates two writes itself.
     *
     * Concurrency: the vaccine row is read with SELECT ... FOR UPDATE
     * (findByIdForUpdate). Two clients vaccinating with the last dose are serialized:
     * the second one waits, then sees stock 0 and gets 409.
     * The same lock also protects the "next dose number" calculation.
     *
     * Server authority: the client sends only petId, vaccineId and an optional
     * date. The dose number, the stock change and the default date are decided here.
     */
    @Transactional
    @PreAuthorize("hasRole('MANAGER')")
    public VaccinationResultDTO vaccinate(CreateVaccinationRequest request) {
        Pet pet = petRepository.findById(request.getPetId())
                .orElseThrow(() -> new ResourceNotFoundException("Pet not found with id: " + request.getPetId()));
        Vaccine vaccine = vaccineRepository.findByIdForUpdate(request.getVaccineId())
                .orElseThrow(
                        () -> new ResourceNotFoundException("Vaccine not found with id: " + request.getVaccineId()));

        if (vaccine.getStockDoses() <= 0) {
            // Nothing has been written yet, so there is nothing to undo.
            throw new ConflictException("Vaccine '" + vaccine.getName()
                    + "' is out of stock. No vaccination was recorded.");
        }

        LocalDate date = request.getDateGiven() != null ? request.getDateGiven() : LocalDate.now();
        int doseNumber = recordRepository.findMaxDoseNumber(pet.getId(), vaccine.getId()) + 1;

        // write 1: use up one dose (sent to MySQL by the flush below)
        vaccine.setStockDoses(vaccine.getStockDoses() - 1);
        // write 2: insert the record. saveAndFlush sends BOTH SQL statements to MySQL
        // right now, still inside the open transaction, so a later failure really has something to roll back.
        VaccinationRecord record = recordRepository.saveAndFlush(pet.vaccinate(vaccine, date, doseNumber));

        // Test-only hook (no-op in normal runtime). Allows integration tests to fail AFTER both writes flushed.
        postWriteHook.afterFlush();

        return new VaccinationResultDTO(toDTO(record, pet.getId(), vaccine), vaccine.getStockDoses());
    }

    private VaccinationRecordDTO toDTO(VaccinationRecord r, Long petId, Vaccine vaccine) {
        return new VaccinationRecordDTO(r.getId(), petId, vaccine.getId(), vaccine.getName(),
                r.getDateGiven(), r.getDoseNumber());
    }
}
