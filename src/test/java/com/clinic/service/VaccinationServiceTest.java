package com.clinic.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.clinic.dto.request.CreateVaccinationRequest;
import com.clinic.dto.response.VaccinationResultDTO;
import com.clinic.exception.ConflictException;
import com.clinic.exception.ResourceNotFoundException;
import com.clinic.model.AppUser;
import com.clinic.model.Pet;
import com.clinic.model.VaccinationRecord;
import com.clinic.model.Vaccine;
import com.clinic.repository.PetRepository;
import com.clinic.repository.VaccinationRecordRepository;
import com.clinic.repository.VaccineRepository;

@ExtendWith(MockitoExtension.class)
class VaccinationServiceTest {

    @Mock
    private VaccinationRecordRepository recordRepository;
    @Mock
    private PetRepository petRepository;
    @Mock
    private VaccineRepository vaccineRepository;

    private VaccinationService service;

    @BeforeEach
    void setUp() {
        service = new VaccinationService(recordRepository, petRepository, vaccineRepository);
    }

    @Test
    void vaccinatesPetAndDecrementsStockWithComputedDoseNumber() {
        AppUser owner = new AppUser("maria.santos", "maria@example.com");
        Pet pet = new Pet("Buddy", "Dog", "MC-1001");
        owner.addPet(pet);
        Vaccine vaccine = new Vaccine("Rabies", 5);

        CreateVaccinationRequest request = new CreateVaccinationRequest();
        request.setPetId(1L);
        request.setVaccineId(2L);

        when(petRepository.findById(1L)).thenReturn(Optional.of(pet));
        when(vaccineRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(vaccine));
        when(recordRepository.findMaxDoseNumber(any(), any())).thenReturn(2);
        when(recordRepository.saveAndFlush(any(VaccinationRecord.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        VaccinationResultDTO result = service.vaccinate(request);

        assertThat(vaccine.getStockDoses()).isEqualTo(4);
        assertThat(result.getRemainingStock()).isEqualTo(4);
        assertThat(result.getRecord().getDoseNumber()).isEqualTo(3);
        assertThat(result.getRecord().getDateGiven()).isEqualTo(LocalDate.now());
        assertThat(result.getRecord().getVaccineName()).isEqualTo("Rabies");
        verify(recordRepository).saveAndFlush(any(VaccinationRecord.class));
    }

    @Test
    void rejectsVaccinationWhenNoDosesRemain() {
        Pet pet = new Pet("Coco", "Dog", "MC-1007");
        Vaccine emptyVaccine = new Vaccine("Bordetella", 0);

        CreateVaccinationRequest request = new CreateVaccinationRequest();
        request.setPetId(3L);
        request.setVaccineId(4L);

        when(petRepository.findById(3L)).thenReturn(Optional.of(pet));
        when(vaccineRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(emptyVaccine));

        assertThatThrownBy(() -> service.vaccinate(request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("out of stock");

        assertThat(emptyVaccine.getStockDoses()).isZero();
        verify(recordRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsVaccinationWhenPetDoesNotExist() {
        CreateVaccinationRequest request = new CreateVaccinationRequest();
        request.setPetId(999L);
        request.setVaccineId(1L);

        when(petRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.vaccinate(request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("999");

        verify(vaccineRepository, never()).findByIdForUpdate(any());
        verify(recordRepository, never()).saveAndFlush(any());
    }
}
