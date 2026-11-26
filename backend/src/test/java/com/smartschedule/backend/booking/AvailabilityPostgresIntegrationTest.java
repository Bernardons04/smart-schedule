package com.smartschedule.backend.booking;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * Integration test for public endpoints:
 * - GET /api/v1/public/organizations/{slug}
 * - GET /api/v1/organizations/{orgId}/availability
 * Tests executed without JWT auth headers (verifying permitAll).
 */
@SpringBootTest
@ActiveProfiles("local")
class AvailabilityPostgresIntegrationTest {

    private static final String PG_URL      = "jdbc:postgresql://127.0.0.1:5433/smartschedule";
    private static final String FLYWAY_USER = "postgres";
    private static final String FLYWAY_PASS = "postgres";

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",          () -> PG_URL);
        registry.add("spring.datasource.username",     () -> FLYWAY_USER);
        registry.add("spring.datasource.password",     () -> FLYWAY_PASS);
        registry.add("spring.flyway.enabled",          () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    private UUID orgId;
    private UUID userId;
    private UUID profId;
    private UUID service1Id;
    private UUID service2InactiveId;
    private String orgSlug;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders
            .webAppContextSetup(context)
            .apply(springSecurity())
            .build();

        orgId               = UUID.randomUUID();
        userId              = UUID.randomUUID();
        profId              = UUID.randomUUID();
        service1Id          = UUID.randomUUID();
        service2InactiveId  = UUID.randomUUID();
        orgSlug             = "public-test-org-" + orgId.toString().substring(0, 8);

        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            // 1. User
            stmt.execute("""
                INSERT INTO users (id, auth_id, email, name, avatar_url, created_at, updated_at)
                VALUES ('%s', '%s', 'public-prof-%s@example.com', 'Barbeiro Teste', 'avatar.png', NOW(), NOW())
                """.formatted(userId, UUID.randomUUID(), userId));

            // 2. Organization
            stmt.execute("""
                INSERT INTO organizations (id, name, slug, cancellation_notice_hours, created_at, updated_at)
                VALUES ('%s', 'Barbearia Publica', '%s', 2, NOW(), NOW())
                """.formatted(orgId, orgSlug));

            // 3. Member (Active)
            stmt.execute("""
                INSERT INTO organization_members (organization_id, user_id, role, is_active, created_at)
                VALUES ('%s', '%s', 'OWNER', true, NOW())
                """.formatted(orgId, userId));

            // 4. Professional (Active)
            stmt.execute("""
                INSERT INTO professionals (id, organization_id, user_id, bio, is_active, created_at, updated_at)
                VALUES ('%s', '%s', '%s', 'Bio Especialista', true, NOW(), NOW())
                """.formatted(profId, orgId, userId));

            // 5. Active Service
            stmt.execute("""
                INSERT INTO services (id, organization_id, name, price_cents, duration_minutes, is_active, created_at, updated_at)
                VALUES ('%s', '%s', 'Corte Ativo', 4500, 30, true, NOW(), NOW())
                """.formatted(service1Id, orgId));

            // 6. Inactive Service
            stmt.execute("""
                INSERT INTO services (id, organization_id, name, price_cents, duration_minutes, is_active, created_at, updated_at)
                VALUES ('%s', '%s', 'Serviço Inativo', 8000, 60, false, NOW(), NOW())
                """.formatted(service2InactiveId, orgId));

            // 7. Associations: Prof associated with both
            stmt.execute("""
                INSERT INTO professional_services (professional_id, service_id, organization_id)
                VALUES ('%s', '%s', '%s')
                """.formatted(profId, service1Id, orgId));

            stmt.execute("""
                INSERT INTO professional_services (professional_id, service_id, organization_id)
                VALUES ('%s', '%s', '%s')
                """.formatted(profId, service2InactiveId, orgId));

            // 8. Working hours on all days 09:00 to 12:00
            for (int d = 1; d <= 7; d++) {
                stmt.execute("""
                    INSERT INTO working_hours (id, professional_id, day_of_week, start_time, end_time, created_at)
                    VALUES ('%s', '%s', %d, '09:00:00', '12:00:00', NOW())
                    """.formatted(UUID.randomUUID(), profId, d));
            }
        }
    }

    @AfterEach
    void cleanUp() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {
            stmt.execute("DELETE FROM working_hours WHERE professional_id = '%s'".formatted(profId));
            stmt.execute("DELETE FROM professional_services WHERE professional_id = '%s'".formatted(profId));
            stmt.execute("DELETE FROM services WHERE organization_id = '%s'".formatted(orgId));
            stmt.execute("DELETE FROM professionals WHERE id = '%s'".formatted(profId));
            stmt.execute("DELETE FROM organization_members WHERE organization_id = '%s'".formatted(orgId));
            stmt.execute("DELETE FROM organizations WHERE id = '%s'".formatted(orgId));
            stmt.execute("DELETE FROM users WHERE id = '%s'".formatted(userId));
        }
    }

    @Test
    @DisplayName("GET /api/v1/public/organizations/{slug} returns public details without auth and excludes inactive services")
    void getPublicOrganizationSuccess() throws Exception {
        mockMvc.perform(get("/api/v1/public/organizations/{slug}", orgSlug))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name", is("Barbearia Publica")))
            .andExpect(jsonPath("$.cancellationNoticeHours", is(2)))
            .andExpect(jsonPath("$.services", hasSize(1)))
            .andExpect(jsonPath("$.services[0].id", is(service1Id.toString())))
            .andExpect(jsonPath("$.services[0].name", is("Corte Ativo")))
            .andExpect(jsonPath("$.professionals", hasSize(1)))
            .andExpect(jsonPath("$.professionals[0].id", is(profId.toString())))
            .andExpect(jsonPath("$.professionals[0].name", is("Barbeiro Teste")))
            // serviceIds MUST contain ONLY service1Id (inactive service2Id must be filtered out!)
            .andExpect(jsonPath("$.professionals[0].serviceIds", hasSize(1)))
            .andExpect(jsonPath("$.professionals[0].serviceIds[0]", is(service1Id.toString())));
    }

    @Test
    @DisplayName("GET /api/v1/organizations/{orgId}/availability returns available slots without auth for future date")
    void getAvailabilitySuccess() throws Exception {
        // Query for 30 days in the future to ensure all daytime slots are in the future
        LocalDate futureDate = LocalDate.now().plusDays(30);

        mockMvc.perform(get("/api/v1/organizations/{orgId}/availability", orgId)
                .param("professionalId", profId.toString())
                .param("serviceId", service1Id.toString())
                .param("date", futureDate.toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.date", is(futureDate.toString())))
            .andExpect(jsonPath("$.timeZone", is("America/Sao_Paulo")))
            // 09:00 to 12:00 with 30-min duration has 6 slots: 09:00, 09:30, 10:00, 10:30, 11:00, 11:30
            .andExpect(jsonPath("$.slots", hasSize(6)));
    }
}
