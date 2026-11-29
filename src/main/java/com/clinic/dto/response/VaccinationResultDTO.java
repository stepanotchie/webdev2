package com.clinic.dto.response;

/** Response of the vaccination workflow: the new record plus the stock the server left behind. */
public class VaccinationResultDTO {
    private VaccinationRecordDTO record;
    private int remainingStock;

    public VaccinationResultDTO() {
    }

    public VaccinationResultDTO(VaccinationRecordDTO record, int remainingStock) {
        this.record = record;
        this.remainingStock = remainingStock;
    }

    public VaccinationRecordDTO getRecord() { return record; }
    public int getRemainingStock() { return remainingStock; }
}
