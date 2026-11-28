package com.smartschedule.backend.organization.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartschedule.backend.common.config.CorsConfig;
import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.common.exception.GlobalExceptionHandler;
import com.smartschedule.backend.identity.config.JwtAuthenticationConverter;
import com.smartschedule.backend.identity.config.SupabaseJwtProperties;
import com.smartschedule.backend.identity.dto.UserResponse;
import com.smartschedule.backend.identity.exception.IdentityConflictException;
import com.smartschedule.backend.identity.service.UserService;
import com.smartschedule.backend.organization.dto.CreateOrganizationRequest;
import com.smartschedule.backend.organization.dto.OrganizationResponse;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.service.OrganizationService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {OrganizationController.class, GlobalExceptionHandler.class})
@Import({TimeConfig.class, CorsConfig.class, JwtAuthenticationConverter.class, SupabaseJwtProperties.class})
class OrganizationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrganizationService organizationService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    @DisplayName("Primeiro acesso: usuário inexistente é reconciliado antes de listar organizações")
    void shouldReconcileUserBeforeListingOrganizations() throws Exception {
        UUID authId = UUID.randomUUID();
        UserResponse userResponse = new UserResponse(
            UUID.randomUUID(), authId, "owner@example.com", "Owner Name", null, null, Instant.now(), Instant.now()
        );

        when(userService.reconcileUser(eq(authId), eq("owner@example.com"), eq("Owner Name"), any()))
            .thenReturn(userResponse);

        OrganizationResponse orgResponse = new OrganizationResponse(
            UUID.randomUUID(), "Barbearia Top", "barbearia-top", null, null, "Rua A", "+5511999999999", 2, "#0F5257", "dark", MemberRole.OWNER, Instant.now(), Instant.now()
        );
        when(organizationService.getUserOrganizations(eq(authId)))
            .thenReturn(List.of(orgResponse));

        mockMvc.perform(get("/api/v1/organizations")
                .with(jwt().jwt(jwt -> jwt
                    .subject(authId.toString())
                    .claim("email", "owner@example.com")
                    .claim("name", "Owner Name")
                )))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].name").value("Barbearia Top"))
            .andExpect(jsonPath("$[0].role").value("OWNER"));

        InOrder inOrder = inOrder(userService, organizationService);
        inOrder.verify(userService).reconcileUser(eq(authId), eq("owner@example.com"), eq("Owner Name"), any());
        inOrder.verify(organizationService).getUserOrganizations(eq(authId));
    }

    @Test
    @DisplayName("Primeiro acesso: usuário inexistente é reconciliado antes de criar organização")
    void shouldReconcileUserBeforeCreatingOrganization() throws Exception {
        UUID authId = UUID.randomUUID();
        UserResponse userResponse = new UserResponse(
            UUID.randomUUID(), authId, "creator@example.com", "Creator", null, null, Instant.now(), Instant.now()
        );

        when(userService.reconcileUser(eq(authId), eq("creator@example.com"), eq("Creator"), any()))
            .thenReturn(userResponse);

        UUID orgId = UUID.randomUUID();
        OrganizationResponse orgResponse = new OrganizationResponse(
            orgId, "Nova Barbearia", "nova-barbearia", null, null, "Rua B", "+5511988888888", 2, "#0F5257", "dark", MemberRole.OWNER, Instant.now(), Instant.now()
        );

        String requestJson = """
            {
                "name": "Nova Barbearia",
                "addressText": "Rua B",
                "contactPhone": "+5511988888888",
                "cancellationNoticeHours": 2
            }
        """;

        when(organizationService.createOrganization(eq(authId), any(CreateOrganizationRequest.class)))
            .thenReturn(orgResponse);

        mockMvc.perform(post("/api/v1/organizations")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestJson)
                .with(jwt().jwt(jwt -> jwt
                    .subject(authId.toString())
                    .claim("email", "creator@example.com")
                    .claim("name", "Creator")
                )))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(orgId.toString()))
            .andExpect(jsonPath("$.name").value("Nova Barbearia"));

        InOrder inOrder = inOrder(userService, organizationService);
        inOrder.verify(userService).reconcileUser(eq(authId), eq("creator@example.com"), eq("Creator"), any());
        inOrder.verify(organizationService).createOrganization(eq(authId), any(CreateOrganizationRequest.class));
    }

    @Test
    @DisplayName("Extração correta de dados de metadata quando name não está na raiz")
    void shouldExtractNameFromUserMetadataMapWhenReconciling() throws Exception {
        UUID authId = UUID.randomUUID();
        when(userService.reconcileUser(eq(authId), eq("meta@example.com"), eq("Full Meta Name"), any()))
            .thenReturn(new UserResponse(UUID.randomUUID(), authId, "meta@example.com", "Full Meta Name", null, null, Instant.now(), Instant.now()));

        when(organizationService.getUserOrganizations(eq(authId)))
            .thenReturn(List.of());

        mockMvc.perform(get("/api/v1/organizations")
                .with(jwt().jwt(jwt -> jwt
                    .subject(authId.toString())
                    .claim("email", "meta@example.com")
                    .claim("user_metadata", Map.of("full_name", "Full Meta Name"))
                )))
            .andExpect(status().isOk());

        verify(userService).reconcileUser(eq(authId), eq("meta@example.com"), eq("Full Meta Name"), any());
    }

    @Test
    @DisplayName("Falha na reconciliação por conflito de identidade impede a operação de organização")
    void shouldAbortOrganizationOperationWhenReconciliationFails() throws Exception {
        UUID authId = UUID.randomUUID();

        when(userService.reconcileUser(eq(authId), eq("conflict@example.com"), any(), any()))
            .thenThrow(new IdentityConflictException("Email already linked to another authentication account"));

        mockMvc.perform(get("/api/v1/organizations")
                .with(jwt().jwt(jwt -> jwt
                    .subject(authId.toString())
                    .claim("email", "conflict@example.com")
                )))
            .andExpect(status().isConflict());

        verifyNoInteractions(organizationService);
    }

    @Test
    @DisplayName("Validação do UpdateOrganizationRequest rejeita themeMode inválido como SYSTEM")
    void shouldRejectInvalidThemeModeInUpdateRequest() throws Exception {
        UUID authId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/v1/organizations/" + orgId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "themeMode": "SYSTEM"
                    }
                """)
                .with(jwt().jwt(jwt -> jwt
                    .subject(authId.toString())
                    .claim("email", "owner@example.com")
                    .claim("name", "Owner Name")
                )))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(organizationService);
    }

    @Test
    @DisplayName("Validação do UpdateOrganizationRequest aceita themeMode light e dark")
    void shouldAcceptValidThemeModesInUpdateRequest() throws Exception {
        UUID authId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();

        OrganizationResponse orgResponse = new OrganizationResponse(
            orgId, "Barbearia", "barbearia", null, null, null, null, 2, "#0F5257", "light", MemberRole.OWNER, Instant.now(), Instant.now()
        );
        when(organizationService.updateOrganization(eq(authId), eq(orgId), any())).thenReturn(orgResponse);

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch("/api/v1/organizations/" + orgId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "themeMode": "light",
                        "primaryColor": "#123456"
                    }
                """)
                .with(jwt().jwt(jwt -> jwt
                    .subject(authId.toString())
                    .claim("email", "owner@example.com")
                    .claim("name", "Owner Name")
                )))
            .andExpect(status().isOk());
    }
}
