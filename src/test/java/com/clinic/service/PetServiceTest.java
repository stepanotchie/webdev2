package com.clinic.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.clinic.dto.request.CreatePetRequest;
import com.clinic.dto.response.PetDTO;
import com.clinic.exception.ConflictException;
import com.clinic.exception.DuplicateResourceException;
import com.clinic.exception.InvalidRequestException;
import com.clinic.model.AppUser;
import com.clinic.model.Pet;
import com.clinic.repository.AppUserRepository;
import com.clinic.repository.PetRepository;
import com.clinic.repository.VaccinationRecordRepository;

@ExtendWith(MockitoExtension.class)
class PetServiceTest {

    @Mock
    private PetRepository petRepository;
    @Mock
    private AppUserRepository appUserRepository;
    @Mock
    private VaccinationRecordRepository recordRepository;

    private PetService service;

    @BeforeEach
    void setUp() {
        service = new PetService(petRepository, appUserRepository, recordRepository);
    }

    @Test
    void createTrimsFieldsAndNormalizesBlankContactEmailToNull() {
        AppUser owner = new AppUser("maria.santos", "maria@example.com");
        CreatePetRequest request = new CreatePetRequest("  Buddy  ", "  Dog ", " MC-9001 ", 1L);
        request.setContactEmail("   ");

        when(appUserRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(petRepository.existsByMicroChipNumberIgnoreCase("MC-9001")).thenReturn(false);
        when(petRepository.save(any(Pet.class))).thenAnswer(inv -> inv.getArgument(0));

        PetDTO saved = service.create(request);

        assertThat(saved.getName()).isEqualTo("Buddy");
        assertThat(saved.getSpecies()).isEqualTo("Dog");
        assertThat(saved.getMicroChipNumber()).isEqualTo("MC-9001");
        assertThat(saved.getContactEmail()).isNull();
        verify(petRepository).save(any(Pet.class));
    }

    @Test
    void rejectsCreateWhenTrimmedNameIsTooShort() {
        CreatePetRequest request = new CreatePetRequest(" A ", "Dog", "MC-9002", 1L);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("between 2 and 100");

        verify(petRepository, never()).save(any());
    }

    @Test
    void rejectsCreateWhenMicrochipAlreadyExistsIgnoringCase() {
        AppUser owner = new AppUser("maria.santos", "maria@example.com");
        CreatePetRequest request = new CreatePetRequest("Buddy", "Dog", "mc-1001", 1L);

        when(appUserRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(petRepository.existsByMicroChipNumberIgnoreCase("mc-1001")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("mc-1001");

        verify(petRepository, never()).save(any());
    }

    @Test
    void rejectsDeleteWhenPetHasVaccinationHistory() {
        AppUser owner = new AppUser("maria.santos", "maria@example.com");
        Pet pet = new Pet("Buddy", "Dog", "MC-1001");
        owner.addPet(pet);

        when(petRepository.findById(1L)).thenReturn(Optional.of(pet));
        when(recordRepository.countByPetId(1L)).thenReturn(3L);

        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("3 vaccination record(s)");

        verify(petRepository, never()).delete(any());
    }
}
