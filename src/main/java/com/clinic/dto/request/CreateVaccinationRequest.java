package com.clinic.dto.request;

import java.time.LocalDate;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;

/**
 * Body of POST /api/vaccinations (the business workflow).
 * The client only says WHICH pet, WHICH vaccine and (optionally) WHEN. The server decides the dose number
 * and the stock change, so neither doseNumber nor any stock value is accepted here.
 */
public class CreateVaccinationRequest {

    @NotNull(message = "Pet id is required")
    @Min(value = 1, message = "Pet id must be at least 1")
    private Long petId;

    @NotNull(message = "Vaccine id is required")
    @Min(value = 1, message = "Vaccine id must be at least 1")
    private Long vaccineId;

    // Optional. When it is missing the server uses today's date.
    @PastOrPresent(message = "Date given cannot be in the future")
    private LocalDate dateGiven;

    public CreateVaccinationRequest() {
    }

    public Long getPetId() {
        return petId;
    }

    public void setPetId(Long petId) {
        this.petId = petId;
    }

    public Long getVaccineId() {
        return vaccineId;
    }

    public void setVaccineId(Long vaccineId) {
        this.vaccineId = vaccineId;
    }

    public LocalDate getDateGiven() {
        return dateGiven;
    }

    public void setDateGiven(LocalDate dateGiven) {
        this.dateGiven = dateGiven;
    }
}
