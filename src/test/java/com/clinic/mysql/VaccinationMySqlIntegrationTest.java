package com.clinic.mysql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Map;

import javax.sql.DataSource;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;

import com.clinic.dto.request.CreateVaccinationRequest;
import com.clinic.dto.response.VaccinationResultDTO;
import com.clinic.service.TestVaccinationPostWriteHook;
import com.clinic.service.VaccinationService;

/**
 * Real MySQL transaction and constraint integration tests targeting ONLY {@code webdev2_clinic_test}.
 *
 * <p>CRITICAL: Neither this class nor any test method is annotated {@code @Transactional}.
 * Each call to {@link VaccinationService#vaccinate} crosses the real Spring transaction boundary
 * and commits or rolls back in MySQL before {@code independentJdbc} queries the committed state
 * from a fresh database connection, avoiding the {@code @Transactional} test false-positive trap.
 */
@SpringBootTest
@ActiveProfiles("mysql-test")
class VaccinationMySqlIntegrationTest {

    private static final String EXPECTED_TEST_DB = "webdev2_clinic_test";
    /** MySQL ER_CHECK_CONSTRAINT_VIOLATED. Spring has no DataIntegrityViolationException mapping for it. */
    private static final int MYSQL_CHECK_CONSTRAINT_VIOLATED = 3819;

    @Autowired
    private VaccinationService vaccinationService;
    @Autowired
    private TestVaccinationPostWriteHook postWriteHook;
    @Autowired
    private DataSource dataSource;

    private JdbcTemplate independentJdbc;

    @BeforeEach
    void verifySafeTestDatabaseAndResetFixtures() {
        postWriteHook.reset();
        independentJdbc = new JdbcTemplate(dataSource);

        String activeDb = independentJdbc.queryForObject("SELECT DATABASE()", String.class);
        if (!EXPECTED_TEST_DB.equals(activeDb)) {
            throw new IllegalStateException(
                    "SAFETY ABORT: MySQL integration tests must target '" + EXPECTED_TEST_DB
                            + "', but active database is '" + activeDb + "'");
        }

        // Deterministic seed reset in child-to-parent order matching db/seed.sql
        independentJdbc.update("DELETE FROM vaccination_record");
        independentJdbc.update("DELETE FROM pet");
        independentJdbc.update("DELETE FROM app_user");
        independentJdbc.update("DELETE FROM vaccine");

        independentJdbc.update("INSERT INTO app_user (id, username, email, created_at) VALUES "
                + "(1, 'maria.santos', 'maria.santos@example.com', '2026-11-01'), "
                + "(2, 'juan.delacruz', 'juan.delacruz@example.com', '2026-11-01'), "
                + "(3, 'ana.reyes', 'ana.reyes@example.com', '2026-11-02')");

        independentJdbc.update("INSERT INTO vaccine (id, name, stock_doses) VALUES "
                + "(1, 'Rabies', 25), "
                + "(2, 'DHPP', 18), "
                + "(3, 'FVRCP', 12), "
                + "(4, 'Bordetella', 0)");

        independentJdbc.update("INSERT INTO pet (id, owner_id, name, species, micro_chip_number, contact_email) VALUES "
                + "(1, 1, 'Buddy', 'Dog', 'MC-1001', 'maria.santos@example.com'), "
                + "(2, 1, 'Luna', 'Cat', 'MC-1002', NULL), "
                + "(3, 1, 'Coco', 'Dog', 'MC-1007', NULL), "
                + "(4, 2, 'Max', 'Dog', 'MC-1003', NULL), "
                + "(5, 2, 'Milo', 'Cat', 'MC-1004', NULL), "
                + "(6, 2, 'Nala', 'Cat', 'MC-1008', NULL), "
                + "(7, 3, 'Rocky', 'Dog', 'MC-1005', NULL), "
                + "(8, 3, 'Bella', 'Rabbit', 'MC-1006', NULL)");

        independentJdbc.update("INSERT INTO vaccination_record (id, pet_id, vaccine_id, date_given, dose_number) VALUES "
                + "(1, 1, 1, '2026-01-10', 1), "
                + "(2, 1, 2, '2026-01-10', 1), "
                + "(3, 1, 2, '2026-02-07', 2), "
                + "(4, 2, 3, '2026-03-02', 1), "
                + "(5, 4, 1, '2026-04-15', 1), "
                + "(6, 7, 2, '2026-05-20', 1)");
    }

    @AfterEach
    void cleanupHook() {
        postWriteHook.reset();
    }

    @Test
    @WithMockUser(username = "clinic.manager", roles = "MANAGER")
    void vaccinateCommitsBothTablesAcrossRealServiceTransaction() {
        Integer beforeStock = independentJdbc.queryForObject(
                "SELECT stock_doses FROM vaccine WHERE id = 1", Integer.class);
        Integer beforeRecords = independentJdbc.queryForObject(
                "SELECT COUNT(*) FROM vaccination_record", Integer.class);
        assertThat(beforeStock).isEqualTo(25);
        assertThat(beforeRecords).isEqualTo(6);

        CreateVaccinationRequest request = new CreateVaccinationRequest();
        request.setPetId(3L);      // Coco (0 prior records)
        request.setVaccineId(1L);  // Rabies
        request.setDateGiven(LocalDate.of(2026, 12, 6));

        VaccinationResultDTO result = vaccinationService.vaccinate(request);

        assertThat(result.getRemainingStock()).isEqualTo(24);
        assertThat(result.getRecord().getDoseNumber()).isEqualTo(1);

        // Verify committed state from an independent SQL query outside any test transaction
        Integer afterStock = independentJdbc.queryForObject(
                "SELECT stock_doses FROM vaccine WHERE id = 1", Integer.class);
        Integer afterRecords = independentJdbc.queryForObject(
                "SELECT COUNT(*) FROM vaccination_record", Integer.class);
        Map<String, Object> cocoRow = independentJdbc.queryForMap(
                "SELECT pet_id, vaccine_id, dose_number FROM vaccination_record WHERE pet_id = 3 AND vaccine_id = 1");

        assertThat(afterStock).isEqualTo(24);
        assertThat(afterRecords).isEqualTo(7);
        assertThat(((Number) cocoRow.get("dose_number")).intValue()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = "clinic.manager", roles = "MANAGER")
    void vaccinateRollsBackBothTablesWhenPostWriteFailureOccurs() {
        Integer beforeStock = independentJdbc.queryForObject(
                "SELECT stock_doses FROM vaccine WHERE id = 2", Integer.class);
        Integer beforeRecords = independentJdbc.queryForObject(
                "SELECT COUNT(*) FROM vaccination_record", Integer.class);
        Long beforeMaxId = independentJdbc.queryForObject(
                "SELECT MAX(id) FROM vaccination_record", Long.class);
        assertThat(beforeStock).isEqualTo(18);
        assertThat(beforeRecords).isEqualTo(6);
        assertThat(beforeMaxId).isEqualTo(6L);

        postWriteHook.failNextWriteOnce();

        CreateVaccinationRequest request = new CreateVaccinationRequest();
        request.setPetId(3L);      // Coco
        request.setVaccineId(2L);  // DHPP
        request.setDateGiven(LocalDate.of(2026, 12, 6));

        assertThatThrownBy(() -> vaccinationService.vaccinate(request))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("after both database writes flushed");

        // Independent SQL read proves BOTH the UPDATE on vaccine and INSERT on vaccination_record rolled back
        Integer afterStock = independentJdbc.queryForObject(
                "SELECT stock_doses FROM vaccine WHERE id = 2", Integer.class);
        Integer afterRecords = independentJdbc.queryForObject(
                "SELECT COUNT(*) FROM vaccination_record", Integer.class);
        Long afterMaxId = independentJdbc.queryForObject(
                "SELECT MAX(id) FROM vaccination_record", Long.class);

        assertThat(afterStock).isEqualTo(18);
        assertThat(afterRecords).isEqualTo(6);
        assertThat(afterMaxId).isEqualTo(6L);
    }

    @Test
    void mysqlEnforcesForeignKeyRestrictAndCheckConstraints() {
        // FOREIGN KEY ... ON DELETE RESTRICT (MySQL error 1451): Buddy (id=1) has vaccination records.
        // Spring translates 1451 to DataIntegrityViolationException.
        assertThatThrownBy(() -> independentJdbc.update("DELETE FROM pet WHERE id = 1"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(independentJdbc.queryForObject("SELECT COUNT(*) FROM pet WHERE id = 1", Integer.class))
                .isEqualTo(1);

        // CHECK (stock_doses >= 0): negative stock is rejected and the row keeps its old value.
        assertMysqlCheckConstraintViolation(
                () -> independentJdbc.update("UPDATE vaccine SET stock_doses = -1 WHERE id = 4"));
        assertThat(independentJdbc.queryForObject("SELECT stock_doses FROM vaccine WHERE id = 4", Integer.class))
                .isZero();

        // CHECK (CHAR_LENGTH(password_hash) = 60 AND password_hash LIKE '$2_$__$%'): a plaintext password
        // can never be stored, and no row is created.
        assertMysqlCheckConstraintViolation(() -> independentJdbc.update(
                "INSERT INTO staff_account (username, password_hash, role_name) VALUES ('bad.user', 'plaintext', 'READER')"));
        assertThat(independentJdbc.queryForObject(
                "SELECT COUNT(*) FROM staff_account WHERE username = 'bad.user'", Integer.class)).isZero();
    }

    /**
     * A CHECK violation reaches Java as MySQL error 3819. Spring's MySQL error-code table does not map 3819, so
     * JdbcTemplate throws UncategorizedSQLException (still a DataAccessException) instead of
     * DataIntegrityViolationException. Asserting the exact MySQL error code proves the database itself, and not
     * some other failure, rejected the statement.
     */
    private static void assertMysqlCheckConstraintViolation(ThrowingCallable statement) {
        Throwable thrown = catchThrowable(statement);
        assertThat(thrown).isInstanceOf(DataAccessException.class);

        Throwable root = thrown;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        assertThat(root).isInstanceOf(SQLException.class);
        assertThat(((SQLException) root).getErrorCode()).isEqualTo(MYSQL_CHECK_CONSTRAINT_VIOLATED);
    }
}
