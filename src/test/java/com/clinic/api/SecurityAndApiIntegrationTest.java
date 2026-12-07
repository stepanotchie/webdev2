package com.clinic.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.clinic.model.AppUser;
import com.clinic.model.Pet;
import com.clinic.model.StaffAccount;
import com.clinic.repository.AppUserRepository;
import com.clinic.repository.PetRepository;
import com.clinic.repository.StaffAccountRepository;
import com.clinic.repository.VaccinationRecordRepository;
import com.clinic.repository.VaccineRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAndApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private VaccinationRecordRepository recordRepository;
    @Autowired
    private PetRepository petRepository;
    @Autowired
    private AppUserRepository appUserRepository;
    @Autowired
    private VaccineRepository vaccineRepository;
    @Autowired
    private StaffAccountRepository staffAccountRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private AppUser seededOwner;
    private Pet seededPet;

    @BeforeEach
    void seedCleanState() {
        recordRepository.deleteAll();
        petRepository.deleteAll();
        appUserRepository.deleteAll();
        vaccineRepository.deleteAll();
        staffAccountRepository.deleteAll();

        seededOwner = appUserRepository.save(new AppUser("maria.santos", "maria@example.com"));
        Pet pet = new Pet("Buddy", "Dog", "MC-1001");
        seededOwner.addPet(pet);
        seededPet = petRepository.save(pet);

        staffAccountRepository.save(new StaffAccount(
                "clinic.manager",
                passwordEncoder.encode("test-manager-passphrase-16"),
                StaffAccount.ROLE_MANAGER));
        staffAccountRepository.save(new StaffAccount(
                "clinic.reader",
                passwordEncoder.encode("test-reader-passphrase-16"),
                StaffAccount.ROLE_READER));
    }

    @Test
    void anonymousReadToProtectedEndpointIsDeniedWith401Json() throws Exception {
        mockMvc.perform(get("/api/pets"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Authentication required. Please sign in."));
    }

    @Test
    @WithMockUser(username = "clinic.reader", roles = "READER")
    void permittedReaderCanListPetsAndViewDetails() throws Exception {
        mockMvc.perform(get("/api/pets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Buddy"));

        mockMvc.perform(get("/api/pets/" + seededPet.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.microChipNumber").value("MC-1001"));
    }

    @Test
    @WithMockUser(username = "clinic.reader", roles = "READER")
    void readerCannotMutateEvenWithValidCsrfTokenReturns403() throws Exception {
        long beforeCount = petRepository.count();

        mockMvc.perform(post("/api/pets")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(petJson("Luna", "Cat", "MC-2002", seededOwner.getId(), null)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("You do not have permission to do this."));

        assertThat(petRepository.count()).isEqualTo(beforeCount);
    }

    @Test
    @WithMockUser(username = "clinic.manager", roles = "MANAGER")
    void managerWithoutCsrfTokenIsRejectedWith403SecurityTokenMessage() throws Exception {
        long beforeCount = petRepository.count();

        mockMvc.perform(post("/api/pets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(petJson("Luna", "Cat", "MC-2003", seededOwner.getId(), null)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("Security token missing or expired. Please try again."));

        assertThat(petRepository.count()).isEqualTo(beforeCount);
    }

    @Test
    @WithMockUser(username = "clinic.manager", roles = "MANAGER")
    void managerWithValidCsrfCreatesPetAndNormalizesEmptyEmail() throws Exception {
        mockMvc.perform(post("/api/pets")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(petJson("  Luna  ", " Cat ", " MC-2004 ", seededOwner.getId(), "")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/pets/")))
                .andExpect(jsonPath("$.name").value("Luna"))
                .andExpect(jsonPath("$.species").value("Cat"))
                .andExpect(jsonPath("$.microChipNumber").value("MC-2004"))
                .andExpect(jsonPath("$.contactEmail").value(nullValue()));

        assertThat(petRepository.existsByMicroChipNumberIgnoreCase("MC-2004")).isTrue();
    }

    @Test
    @WithMockUser(username = "clinic.manager", roles = "MANAGER")
    void invalidPetPayloadReturns400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/pets")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(petJson("", "Dog", "MC-BAD-1", seededOwner.getId(), "not-an-email")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors[*].field", hasItem("name")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("contactEmail")));

        mockMvc.perform(post("/api/pets")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(petJson(" A ", "Dog", "MC-BAD-2", seededOwner.getId(), null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(username = "clinic.manager", roles = "MANAGER")
    void duplicateMicrochipReturns409AndMissingPetReturns404() throws Exception {
        mockMvc.perform(post("/api/pets")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(petJson("Copy", "Dog", "mc-1001", seededOwner.getId(), null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message", containsString("already exists")));

        mockMvc.perform(get("/api/pets/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Pet not found with id: 999999"));
    }

    @Test
    void fullSessionLoginAndLogoutInvalidatesSessionOnSubsequentRead() throws Exception {
        MvcResult csrfBeforeLogin = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) csrfBeforeLogin.getRequest().getSession(false);
        String loginToken = extractToken(csrfBeforeLogin.getResponse().getContentAsString());

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .session(session)
                        .header("X-CSRF-TOKEN", loginToken)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("username", "clinic.manager")
                        .param("password", "test-manager-passphrase-16"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("clinic.manager"))
                .andExpect(jsonPath("$.role").value("MANAGER"))
                .andReturn();

        MockHttpSession authenticatedSession = (MockHttpSession) loginResult.getRequest().getSession(false);

        mockMvc.perform(get("/api/auth/me").session(authenticatedSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("clinic.manager"));

        MvcResult rotatedCsrf = mockMvc.perform(get("/api/auth/csrf").session(authenticatedSession))
                .andExpect(status().isOk())
                .andReturn();
        String logoutToken = extractToken(rotatedCsrf.getResponse().getContentAsString());

        mockMvc.perform(post("/api/auth/logout")
                        .session(authenticatedSession)
                        .header("X-CSRF-TOKEN", logoutToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/pets").session(authenticatedSession))
                .andExpect(status().isUnauthorized());
    }

    private static String extractToken(String json) {
        Matcher matcher = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private static String petJson(String name, String species, String chip, Long ownerId, String contactEmail) {
        String emailJson = contactEmail == null ? "null" : "\"" + contactEmail + "\"";
        return "{\"name\":\"" + name + "\",\"species\":\"" + species + "\",\"microChipNumber\":\"" + chip
                + "\",\"ownerId\":" + ownerId + ",\"contactEmail\":" + emailJson + "}";
    }
}
