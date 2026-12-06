package com.studymatch.studymatch.controller;

import com.studymatch.studymatch.dto.AdminRequest;
import com.studymatch.studymatch.dto.AdminResponse;
import com.studymatch.studymatch.dto.AdminUpdateRequest;
import com.studymatch.studymatch.dto.AuthResult;
import com.studymatch.studymatch.model.UserRole;
import com.studymatch.studymatch.model.Admin;
import com.studymatch.studymatch.repository.AdminRepository;
import com.studymatch.studymatch.repository.StudentRepository;
import com.studymatch.studymatch.repository.TeacherRepository;
import com.studymatch.studymatch.service.AccountEmails;
import com.studymatch.studymatch.service.AdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminControllerTest {

    private AdminService adminService;
    private MockMvc mockMvc;

    private static final String BODY =
            "{\"nameAdmin\":\"Maria\",\"emailAdmin\":\"maria@studymatch.pt\",\"passwordAdmin\":\"secret-password\"}";

    /**
     * The real service over a mocked admin repository; teachers and students have no accounts (empty mocks),
     * so only the admin repository decides whether the e-mail is free.
     */
    private static AdminService realService(AdminRepository repository) {
        return new AdminService(repository, new AccountEmails(repository,
                Mockito.mock(TeacherRepository.class), Mockito.mock(StudentRepository.class)));
    }

    @BeforeEach
    void setUp() {
        adminService = Mockito.mock(AdminService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminController(adminService)).build();
    }

    @Test
    @DisplayName("POST /api/admin returns 201 with the created admin")
    void createAdminReturns201() throws Exception {
        AdminResponse created = new AdminResponse(1L, "Maria", "maria@studymatch.pt");
        when(adminService.createAdmin(any(AdminRequest.class))).thenReturn(created);

        mockMvc.perform(post("/api/admin").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idAdmin").value(1))
                .andExpect(jsonPath("$.emailAdmin").value("maria@studymatch.pt"));
    }

    @Test
    @DisplayName("POST /api/admin with duplicate email returns 409")
    void createAdminConflictReturns409() throws Exception {
        when(adminService.createAdmin(any(AdminRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "exists"));

        mockMvc.perform(post("/api/admin").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("POST /api/admin sends the service's 409 and 400 messages as { error }, so the form can show them")
    void createAdminErrorsHaveMessage() throws Exception {
        // First call: the e-mail belongs to a teacher (409); second call: the password is too short (400)
        when(adminService.createAdmin(any(AdminRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Já existe um docente com o email maria@studymatch.pt"))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "A palavra-passe tem de ter pelo menos 8 caracteres"));

        // Each status code is kept and the Portuguese message is in the body
        mockMvc.perform(post("/api/admin").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Já existe um docente com o email maria@studymatch.pt"));
        mockMvc.perform(post("/api/admin").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("A palavra-passe tem de ter pelo menos 8 caracteres"));
    }

    @Test
    @DisplayName("POST /api/admin with malformed JSON returns 400")
    void malformedJsonReturns400() throws Exception {
        mockMvc.perform(post("/api/admin").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"emailAdmin\":\"maria@studymatch.pt\",\"passwordAdmin\":\"secret\"}",
            "{\"nameAdmin\":\" \",\"emailAdmin\":\"maria@studymatch.pt\",\"passwordAdmin\":\"secret\"}",
            "{\"nameAdmin\":\"Maria\",\"passwordAdmin\":\"secret\"}",
            "{\"nameAdmin\":\"Maria\",\"emailAdmin\":\"not-an-email\",\"passwordAdmin\":\"secret\"}",
            "{\"nameAdmin\":\"Maria\",\"emailAdmin\":\"maria@studymatch.pt\"}",
            "{\"nameAdmin\":\"Maria\",\"emailAdmin\":\"maria@studymatch.pt\",\"passwordAdmin\":\" \"}"
    })
    @DisplayName("POST /api/admin with an invalid body returns 400 without calling the service")
    void invalidBodyReturns400(String json) throws Exception {
        mockMvc.perform(post("/api/admin").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(adminService);
    }

    @Test
    @DisplayName("GET /api/admin returns the list of admins")
    void getAllAdminsReturnsList() throws Exception {
        when(adminService.getAllAdmins()).thenReturn(List.of(
                new AdminResponse(1L, "A", "a@studymatch.pt"),
                new AdminResponse(2L, "B", "b@studymatch.pt")));

        mockMvc.perform(get("/api/admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].emailAdmin").value("b@studymatch.pt"));
    }

    @Test
    @DisplayName("POST and GET /api/admin never expose the password, even when the stored admin has one")
    void responsesDoNotContainPassword() throws Exception {
        // Uses the real service, so the stored entity (which holds the hash) goes through the real mapping
        String storedHash = "stored-bcrypt-hash";
        Admin stored = new Admin(1L, "Maria", "maria@studymatch.pt", storedHash);
        AdminRepository repository = Mockito.mock(AdminRepository.class);
        when(repository.save(any(Admin.class))).thenReturn(stored);
        when(repository.findAll()).thenReturn(List.of(stored));
        MockMvc realServiceMvc = MockMvcBuilders
                .standaloneSetup(new AdminController(realService(repository))).build();

        realServiceMvc.perform(post("/api/admin").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.emailAdmin").value("maria@studymatch.pt"))
                .andExpect(jsonPath("$.passwordAdmin").doesNotExist())
                .andExpect(content().string(not(containsString(storedHash))))
                .andExpect(content().string(not(containsString("secret"))));

        realServiceMvc.perform(get("/api/admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].emailAdmin").value("maria@studymatch.pt"))
                .andExpect(jsonPath("$[0].passwordAdmin").doesNotExist())
                .andExpect(content().string(not(containsString(storedHash))));
    }

    @Test
    @DisplayName("POST /api/admin ignores an idAdmin sent by the client, so it cannot overwrite an existing admin")
    void clientIdIsIgnored() throws Exception {
        AdminRepository repository = Mockito.mock(AdminRepository.class);
        when(repository.save(any(Admin.class))).thenReturn(new Admin(7L, "Maria", "maria@studymatch.pt", "hash"));
        MockMvc realServiceMvc = MockMvcBuilders
                .standaloneSetup(new AdminController(realService(repository))).build();
        String bodyWithId = "{\"idAdmin\":1,\"nameAdmin\":\"Maria\","
                + "\"emailAdmin\":\"maria@studymatch.pt\",\"passwordAdmin\":\"secret-password\"}";

        realServiceMvc.perform(post("/api/admin").contentType(MediaType.APPLICATION_JSON).content(bodyWithId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idAdmin").value(7));

        ArgumentCaptor<Admin> captor = ArgumentCaptor.forClass(Admin.class);
        verify(repository).save(captor.capture());
        assertNull(captor.getValue().getIdAdmin());
    }

    // ---------- Editing and deleting (issue #112) ----------

    private static final String UPDATE_BODY = "{\"nameAdmin\":\"Maria Silva\",\"emailAdmin\":\"maria.silva@studymatch.pt\"}";

    /** The session of the logged-in administrator with the given id, as Spring Security puts it in the request. */
    private static UsernamePasswordAuthenticationToken loggedInAdmin(long id) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new AuthResult(UserRole.ADMIN, id, "Admin", "admin@studymatch.pt"), null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    @Test
    @DisplayName("PUT /api/admin/{id} returns 200 with the updated admin, without the password")
    void updateAdminReturns200() throws Exception {
        when(adminService.updateAdmin(2L, new AdminUpdateRequest("Maria Silva", "maria.silva@studymatch.pt")))
                .thenReturn(new AdminResponse(2L, "Maria Silva", "maria.silva@studymatch.pt"));

        // The body has no password: it is optional when editing
        mockMvc.perform(put("/api/admin/2").principal(loggedInAdmin(1L))
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATE_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nameAdmin").value("Maria Silva"))
                .andExpect(jsonPath("$.passwordAdmin").doesNotExist());
    }

    @Test
    @DisplayName("PUT /api/admin/{id} returns the errors of the service (400, 404, 409) with their message")
    void updateAdminErrorsHaveMessage() throws Exception {
        // One error per call: short password, missing admin, e-mail in use
        when(adminService.updateAdmin(any(), any(AdminUpdateRequest.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "A palavra-passe tem de ter pelo menos 8 caracteres"))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Administrador 2 não encontrado"))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Já existe um docente com o email maria.silva@studymatch.pt"));

        // Each status reaches the browser with { error }, so the form can show it
        mockMvc.perform(put("/api/admin/2").contentType(MediaType.APPLICATION_JSON).content(UPDATE_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("A palavra-passe tem de ter pelo menos 8 caracteres"));
        mockMvc.perform(put("/api/admin/2").contentType(MediaType.APPLICATION_JSON).content(UPDATE_BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Administrador 2 não encontrado"));
        mockMvc.perform(put("/api/admin/2").contentType(MediaType.APPLICATION_JSON).content(UPDATE_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Já existe um docente com o email maria.silva@studymatch.pt"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"emailAdmin\":\"maria@studymatch.pt\"}",
            "{\"nameAdmin\":\" \",\"emailAdmin\":\"maria@studymatch.pt\"}",
            "{\"nameAdmin\":\"Maria\"}",
            "{\"nameAdmin\":\"Maria\",\"emailAdmin\":\"not-an-email\"}"
    })
    @DisplayName("PUT /api/admin/{id} without a name or a valid e-mail returns 400 without calling the service")
    void invalidUpdateBodyReturns400(String json) throws Exception {
        mockMvc.perform(put("/api/admin/2").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(adminService);
    }

    @Test
    @DisplayName("An admin editing their own data gets the new name and e-mail in the session")
    void updateOwnDataRefreshesSession() throws Exception {
        when(adminService.updateAdmin(any(), any(AdminUpdateRequest.class)))
                .thenReturn(new AdminResponse(1L, "Maria Silva", "maria.silva@studymatch.pt"));
        MockHttpSession session = new MockHttpSession();

        // Admin 1 edits admin 1
        mockMvc.perform(put("/api/admin/1").principal(loggedInAdmin(1L)).session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATE_BODY))
                .andExpect(status().isOk());

        // The session now holds the new name and e-mail, with the same id and the ADMIN role
        SecurityContext context = (SecurityContext) session.getAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertEquals(new AuthResult(UserRole.ADMIN, 1L, "Maria Silva", "maria.silva@studymatch.pt"),
                context.getAuthentication().getPrincipal());
        assertEquals("ROLE_ADMIN", context.getAuthentication().getAuthorities().iterator().next().getAuthority());
    }

    @Test
    @DisplayName("An admin editing another admin keeps their own session as it was")
    void updateOtherAdminKeepsSession() throws Exception {
        when(adminService.updateAdmin(any(), any(AdminUpdateRequest.class)))
                .thenReturn(new AdminResponse(2L, "Maria Silva", "maria.silva@studymatch.pt"));
        MockHttpSession session = new MockHttpSession();

        // Admin 1 edits admin 2
        mockMvc.perform(put("/api/admin/2").principal(loggedInAdmin(1L)).session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATE_BODY))
                .andExpect(status().isOk());

        // Nothing was written in the session of admin 1
        assertNull(session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY));
    }

    @Test
    @DisplayName("DELETE /api/admin/{id} returns 204 and tells the service who is logged in")
    void deleteAdminReturns204() throws Exception {
        mockMvc.perform(delete("/api/admin/2").principal(loggedInAdmin(1L)))
                .andExpect(status().isNoContent());

        // The id of the logged-in admin comes from the session, so the service can refuse their own account
        verify(adminService).deleteAdmin(2L, 1L);
    }

    @Test
    @DisplayName("DELETE /api/admin/{id} returns the 409 and 404 of the service with their message")
    void deleteAdminErrorsHaveMessage() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Não é possível eliminar o último administrador"))
                .when(adminService).deleteAdmin(2L, 1L);
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Administrador 99 não encontrado"))
                .when(adminService).deleteAdmin(99L, 1L);

        // 409: the last admin
        mockMvc.perform(delete("/api/admin/2").principal(loggedInAdmin(1L)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Não é possível eliminar o último administrador"));
        // 404: an admin that does not exist
        mockMvc.perform(delete("/api/admin/99").principal(loggedInAdmin(1L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Administrador 99 não encontrado"));
    }
}
