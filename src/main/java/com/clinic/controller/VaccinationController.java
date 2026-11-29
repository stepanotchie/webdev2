package com.clinic.controller;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.clinic.dto.request.CreateVaccinationRequest;
import com.clinic.dto.response.VaccinationRecordDTO;
import com.clinic.dto.response.VaccinationResultDTO;
import com.clinic.service.VaccinationService;

@RestController
public class VaccinationController {

    private final VaccinationService vaccinationService;

    public VaccinationController(VaccinationService vaccinationService) {
        this.vaccinationService = vaccinationService;
    }

    @GetMapping("/api/pets/{petId}/vaccinations")
    public List<VaccinationRecordDTO> historyForPet(@PathVariable Long petId) {
        return vaccinationService.findByPet(petId);
    }

    // The ONE business endpoint: records the vaccination and uses up one dose in a single transaction.
    @PostMapping("/api/vaccinations")
    public ResponseEntity<VaccinationResultDTO> vaccinate(@Valid @RequestBody CreateVaccinationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(vaccinationService.vaccinate(request));
    }
}
