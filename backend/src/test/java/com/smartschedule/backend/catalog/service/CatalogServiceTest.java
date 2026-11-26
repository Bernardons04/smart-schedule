package com.smartschedule.backend.catalog.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartschedule.backend.catalog.dto.CreateServiceRequest;
import com.smartschedule.backend.catalog.dto.ServiceResponse;
import com.smartschedule.backend.catalog.dto.UpdateServiceRequest;
import com.smartschedule.backend.catalog.dto.UpdateServiceStatusRequest;
import com.smartschedule.backend.catalog.entity.ServiceEntity;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.common.security.MembershipGuard;
import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CatalogServiceTest {

    @Mock
    private ServiceRepository serviceRepository;

    @Mock
    private StorageService storageService;

    @Mock
    private MembershipGuard membershipGuard;

    @Mock
    private com.smartschedule.backend.catalog.repository.ProfessionalServiceRepository professionalServiceRepository;

    @Mock
    private com.smartschedule.backend.organization.repository.ProfessionalRepository professionalRepository;

    private Clock clock;
    private CatalogServiceImpl catalogService;

    private final UUID authId = UUID.randomUUID();
    private final UUID orgId = UUID.randomUUID();
    private final UUID serviceId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(Instant.parse("2026-11-25T12:00:00Z"), ZoneId.of("UTC"));
        catalogService = new CatalogServiceImpl(
                serviceRepository,
                storageService,
                membershipGuard,
                professionalServiceRepository,
                professionalRepository,
                clock
        );
    }

    @Test
    @DisplayName("Create service persists entity and returns response")
    void shouldCreateService() {
        CreateServiceRequest request = new CreateServiceRequest(
                "Corte Masculino",
                "Corte com tesoura e máquina",
                5000,
                "BRL",
                30
        );

        when(serviceRepository.save(any(ServiceEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        ServiceResponse response = catalogService.createService(authId, orgId, request);

        verify(membershipGuard).requireOwner(orgId, authId);
        assertNotNull(response.id());
        assertEquals("Corte Masculino", response.name());
        assertEquals(5000, response.priceCents());
        assertEquals("BRL", response.currency());
        assertEquals(30, response.durationMinutes());
        assertTrue(response.isActive());
        assertNull(response.imageUrl());
    }

    @Test
    @DisplayName("Update service updates fields under lock")
    void shouldUpdateService() {
        ServiceEntity entity = new ServiceEntity(
                serviceId, orgId, "Old Name", "Old Desc", null, 4000, "BRL", 30, true,
                Instant.now(clock), Instant.now(clock)
        );

        when(serviceRepository.findByIdAndOrganizationIdForUpdate(serviceId, orgId))
                .thenReturn(Optional.of(entity));
        when(serviceRepository.save(any(ServiceEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateServiceRequest request = new UpdateServiceRequest(
                "New Name", "New Desc", 5500, "BRL", 45
        );

        ServiceResponse response = catalogService.updateService(authId, orgId, serviceId, request);

        verify(membershipGuard).requireOwner(orgId, authId);
        assertEquals("New Name", response.name());
        assertEquals("New Desc", response.description());
        assertEquals(5500, response.priceCents());
        assertEquals(45, response.durationMinutes());
    }

    @Test
    @DisplayName("Deactivate service sets isActive to false")
    void shouldDeactivateService() {
        ServiceEntity entity = new ServiceEntity(
                serviceId, orgId, "Name", null, null, 3000, "BRL", 30, true,
                Instant.now(clock), Instant.now(clock)
        );

        when(serviceRepository.findByIdAndOrganizationIdForUpdate(serviceId, orgId))
                .thenReturn(Optional.of(entity));

        catalogService.deactivateService(authId, orgId, serviceId);

        verify(membershipGuard).requireOwner(orgId, authId);
        assertFalse(entity.getIsActive());
        verify(serviceRepository).save(entity);
    }

    @Test
    @DisplayName("Update service status allows reactivating an inactive service")
    void shouldReactivateService() {
        ServiceEntity entity = new ServiceEntity(
                serviceId, orgId, "Name", null, null, 3000, "BRL", 30, false,
                Instant.now(clock), Instant.now(clock)
        );

        when(serviceRepository.findByIdAndOrganizationIdForUpdate(serviceId, orgId))
                .thenReturn(Optional.of(entity));
        when(serviceRepository.save(any(ServiceEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        ServiceResponse response = catalogService.updateServiceStatus(
                authId, orgId, serviceId, new UpdateServiceStatusRequest(true)
        );

        verify(membershipGuard).requireOwner(orgId, authId);
        assertTrue(response.isActive());
    }

    @Test
    @DisplayName("Detect image format accepts JPEG, PNG, WebP and rejects invalid bytes")
    void shouldDetectImageFormats() {
        // JPEG magic bytes: FF D8 FF E0 ...
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0, 0, 0, 0, 0, 0, 0};
        var jpeg = CatalogServiceImpl.detectImageFormat(jpegBytes);
        assertNotNull(jpeg);
        assertEquals("image/jpeg", jpeg.mimeType());
        assertEquals("jpg", jpeg.extension());

        // PNG magic bytes: 89 50 4E 47 0D 0A 1A 0A
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        var png = CatalogServiceImpl.detectImageFormat(pngBytes);
        assertNotNull(png);
        assertEquals("image/png", png.mimeType());
        assertEquals("png", png.extension());

        // WebP magic bytes: RIFF....WEBP
        byte[] webpBytes = new byte[]{
                'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'
        };
        var webp = CatalogServiceImpl.detectImageFormat(webpBytes);
        assertNotNull(webp);
        assertEquals("image/webp", webp.mimeType());
        assertEquals("webp", webp.extension());

        // Fake / arbitrary text disguised as image
        byte[] fakeBytes = "Hello World This is not an image".getBytes();
        assertNull(CatalogServiceImpl.detectImageFormat(fakeBytes));
    }

    @Test
    @DisplayName("Upload image rejects file exceeding 2 MB")
    void shouldRejectImageOver2MB() {
        byte[] largeBytes = new byte[2 * 1024 * 1024 + 1];

        assertThrows(BusinessRuleException.class, () ->
                catalogService.uploadServiceImage(authId, orgId, serviceId, largeBytes, "image/jpeg")
        );
    }

    @Test
    @DisplayName("Upload image rejects invalid/fake image bytes")
    void shouldRejectFakeImageBytes() {
        byte[] fakeBytes = "not an image content".getBytes();

        assertThrows(BusinessRuleException.class, () ->
                catalogService.uploadServiceImage(authId, orgId, serviceId, fakeBytes, "image/jpeg")
        );
    }

    @Test
    @DisplayName("Upload valid image updates service imageUrl and delegates to storageService")
    void shouldUploadValidImage() {
        byte[] validPng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

        ServiceEntity entity = new ServiceEntity(
                serviceId, orgId, "Name", null, null, 3000, "BRL", 30, true,
                Instant.now(clock), Instant.now(clock)
        );

        when(serviceRepository.findByIdAndOrganizationIdForUpdate(serviceId, orgId))
                .thenReturn(Optional.of(entity));
        when(storageService.uploadFile(eq("service-images"), any(), any(InputStream.class), eq("image/png"), eq((long) validPng.length)))
                .thenReturn("https://storage.example.com/service-images/path/to/img.png");
        when(serviceRepository.save(any(ServiceEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        ServiceResponse response = catalogService.uploadServiceImage(authId, orgId, serviceId, validPng, "image/png");

        verify(membershipGuard).requireOwner(orgId, authId);
        assertEquals("https://storage.example.com/service-images/path/to/img.png", response.imageUrl());
    }
}
