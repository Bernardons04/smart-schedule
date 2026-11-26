package com.smartschedule.backend.identity.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartschedule.backend.common.config.CorsConfig;
import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.common.exception.GlobalExceptionHandler;
import com.smartschedule.backend.identity.config.JwtAuthenticationConverter;
import com.smartschedule.backend.identity.config.SupabaseJwtProperties;
import com.smartschedule.backend.identity.dto.UpdateProfileRequest;
import com.smartschedule.backend.identity.dto.UserResponse;
import com.smartschedule.backend.identity.service.UserService;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {UserController.class, GlobalExceptionHandler.class})
@Import({TimeConfig.class, CorsConfig.class, JwtAuthenticationConverter.class, SupabaseJwtProperties.class})
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @Test
    void shouldReturn401WhenRequestHasNoToken() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldReturnUserWhenTokenIsValid() throws Exception {
        UUID authId = UUID.randomUUID();
        UserResponse response = new UserResponse(
            UUID.randomUUID(),
            authId,
            "user@example.com",
            "Valid User",
            "https://avatar.com",
            null,
            Instant.now(),
            Instant.now()
        );

        when(userService.reconcileUser(eq(authId), eq("user@example.com"), eq("Valid User"), any()))
            .thenReturn(response);

        mockMvc.perform(get("/api/v1/users/me")
                .with(jwt().jwt(jwt -> jwt
                    .subject(authId.toString())
                    .claim("email", "user@example.com")
                    .claim("name", "Valid User")
                    .claim("email_verified", true)
                )))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value("user@example.com"))
            .andExpect(jsonPath("$.name").value("Valid User"));
    }

    @Test
    void shouldRejectInvalidPhoneOnProfileUpdate() throws Exception {
        UUID authId = UUID.randomUUID();
        String jsonPayload = """
            {
                "name": "New Name",
                "phone": "11999999999"
            }
        """; // Missing + and E.164 format

        mockMvc.perform(patch("/api/v1/users/me")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonPayload)
                .with(jwt().jwt(jwt -> jwt
                    .subject(authId.toString())
                    .claim("email", "user@example.com")
                    .claim("email_verified", true)
                )))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.title").value("Bad Request"));
    }

    @Test
    void shouldUpdateProfileWhenPhoneIsValidE164() throws Exception {
        UUID authId = UUID.randomUUID();
        UpdateProfileRequest request = new UpdateProfileRequest("Updated Name", "+5511999998888");
        UserResponse response = new UserResponse(
            UUID.randomUUID(),
            authId,
            "user@example.com",
            "Updated Name",
            null,
            "+5511999998888",
            Instant.now(),
            Instant.now()
        );

        when(userService.updateProfile(eq(authId), eq(request))).thenReturn(response);

        String jsonPayload = """
            {
                "name": "Updated Name",
                "phone": "+5511999998888"
            }
        """;

        mockMvc.perform(patch("/api/v1/users/me")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonPayload)
                .with(jwt().jwt(jwt -> jwt
                    .subject(authId.toString())
                    .claim("email", "user@example.com")
                    .claim("email_verified", true)
                )))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Updated Name"))
            .andExpect(jsonPath("$.phone").value("+5511999998888"));
    }
}
