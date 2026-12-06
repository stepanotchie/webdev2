package com.clinic.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.clinic.dto.request.OwnerRequest;
import com.clinic.dto.response.OwnerDTO;
import com.clinic.exception.ConflictException;
import com.clinic.exception.DuplicateResourceException;
import com.clinic.exception.ResourceNotFoundException;
import com.clinic.model.AppUser;
import com.clinic.repository.AppUserRepository;
import com.clinic.repository.PetRepository;

@Service
@Transactional(readOnly = true)
public class OwnerService {

    private static final int MAX_PAGE_SIZE = 100;

    private final AppUserRepository appUserRepository;
    private final PetRepository petRepository;

    public OwnerService(AppUserRepository appUserRepository, PetRepository petRepository) {
        this.appUserRepository = appUserRepository;
        this.petRepository = petRepository;
    }

    public Page<OwnerDTO> findAll(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        return appUserRepository
                .findAll(PageRequest.of(safePage, safeSize, Sort.by("username").ascending()))
                .map(this::toDTO);
    }

    public OwnerDTO findById(Long id) {
        return toDTO(getOwner(id));
    }

    @Transactional
    @PreAuthorize("hasRole('MANAGER')")
    public OwnerDTO create(OwnerRequest request) {
        String username = request.getUsername().trim();
        if (appUserRepository.existsByUsernameIgnoreCase(username)) {
            throw new DuplicateResourceException(duplicateMessage(username));
        }
        // The AppUser constructor sets createdAt; the client never sends it.
        AppUser owner = new AppUser(username, request.getEmail().trim());
        return toDTO(appUserRepository.saveAndFlush(owner));
    }

    @Transactional
    @PreAuthorize("hasRole('MANAGER')")
    public OwnerDTO update(Long id, OwnerRequest request) {
        AppUser owner = getOwner(id);
        String username = request.getUsername().trim();
        if (appUserRepository.existsByUsernameIgnoreCaseAndIdNot(username, id)) {
            throw new DuplicateResourceException(duplicateMessage(username));
        }
        owner.setUsername(username);
        owner.setEmail(request.getEmail().trim());
        return toDTO(appUserRepository.saveAndFlush(owner));
    }

    /**
     * DELETE POLICY (documented in docs/week14/lecture.md): an owner that still has pets is NOT deleted and
     * the pets are NOT cascade-deleted. The caller gets 409 and must move or remove the pets first.
     * The database enforces the same rule with fk_pet_owner ... ON DELETE RESTRICT.
     */
    @Transactional
    @PreAuthorize("hasRole('MANAGER')")
    public void delete(Long id) {
        AppUser owner = getOwner(id);
        long pets = petRepository.countByOwnerId(id);
        if (pets > 0) {
            throw new ConflictException("Owner '" + owner.getUsername() + "' (ID " + id + ") still has " + pets
                    + " pet(s) and cannot be deleted. Move or delete those pets first.");
        }
        appUserRepository.delete(owner);
    }

    private AppUser getOwner(Long id) {
        return appUserRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Owner not found with id: " + id));
    }

    private String duplicateMessage(String username) {
        return "An owner with username '" + username + "' already exists";
    }

    private OwnerDTO toDTO(AppUser u) {
        return new OwnerDTO(u.getId(), u.getUsername(), u.getEmail(), u.getCreatedAt());
    }
}
