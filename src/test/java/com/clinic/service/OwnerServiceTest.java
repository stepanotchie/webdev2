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

import com.clinic.dto.request.OwnerRequest;
import com.clinic.dto.response.OwnerDTO;
import com.clinic.exception.ConflictException;
import com.clinic.exception.DuplicateResourceException;
import com.clinic.model.AppUser;
import com.clinic.repository.AppUserRepository;
import com.clinic.repository.PetRepository;

@ExtendWith(MockitoExtension.class)
class OwnerServiceTest {

    @Mock
    private AppUserRepository appUserRepository;
    @Mock
    private PetRepository petRepository;

    private OwnerService service;

    @BeforeEach
    void setUp() {
        service = new OwnerService(appUserRepository, petRepository);
    }

    @Test
    void createsOwnerWithTrimmedUsernameAndEmail() {
        OwnerRequest request = new OwnerRequest("  ana.reyes  ", "  ana@example.com ");
        when(appUserRepository.existsByUsernameIgnoreCase("ana.reyes")).thenReturn(false);
        when(appUserRepository.saveAndFlush(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));

        OwnerDTO created = service.create(request);

        assertThat(created.getUsername()).isEqualTo("ana.reyes");
        assertThat(created.getEmail()).isEqualTo("ana@example.com");
    }

    @Test
    void rejectsCreateWhenUsernameAlreadyExists() {
        OwnerRequest request = new OwnerRequest("maria.santos", "maria@example.com");
        when(appUserRepository.existsByUsernameIgnoreCase("maria.santos")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("maria.santos");

        verify(appUserRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsDeleteWhenOwnerStillHasPets() {
        AppUser owner = new AppUser("maria.santos", "maria@example.com");
        when(appUserRepository.findById(1L)).thenReturn(Optional.of(owner));
        when(petRepository.countByOwnerId(1L)).thenReturn(2L);

        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("2 pet(s)");

        verify(appUserRepository, never()).delete(any());
    }
}
