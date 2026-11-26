package com.smartschedule.backend.catalog.service;

import com.smartschedule.backend.catalog.dto.CreateServiceRequest;
import com.smartschedule.backend.catalog.dto.ServiceResponse;
import com.smartschedule.backend.catalog.dto.UpdateServiceRequest;
import com.smartschedule.backend.catalog.dto.UpdateServiceStatusRequest;
import com.smartschedule.backend.catalog.entity.ServiceEntity;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.common.security.MembershipGuard;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class CatalogServiceImpl implements CatalogService {

    private static final Logger log = LoggerFactory.getLogger(CatalogServiceImpl.class);
    private static final String BUCKET_NAME = "service-images";
    private static final long MAX_IMAGE_SIZE = 2 * 1024 * 1024; // 2 MB

    private final ServiceRepository serviceRepository;
    private final StorageService storageService;
    private final MembershipGuard membershipGuard;
    private final com.smartschedule.backend.catalog.repository.ProfessionalServiceRepository professionalServiceRepository;
    private final com.smartschedule.backend.organization.repository.ProfessionalRepository professionalRepository;
    private final Clock clock;

    public CatalogServiceImpl(ServiceRepository serviceRepository,
                              StorageService storageService,
                              MembershipGuard membershipGuard,
                              com.smartschedule.backend.catalog.repository.ProfessionalServiceRepository professionalServiceRepository,
                              com.smartschedule.backend.organization.repository.ProfessionalRepository professionalRepository,
                              Clock clock) {
        this.serviceRepository = serviceRepository;
        this.storageService = storageService;
        this.membershipGuard = membershipGuard;
        this.professionalServiceRepository = professionalServiceRepository;
        this.professionalRepository = professionalRepository;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceResponse> listServices(UUID authId, UUID organizationId, boolean activeOnly) {
        membershipGuard.requireActiveMember(organizationId, authId);
        List<ServiceEntity> entities = activeOnly
                ? serviceRepository.findAllByOrganizationIdAndIsActiveTrue(organizationId)
                : serviceRepository.findAllByOrganizationId(organizationId);

        return entities.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ServiceResponse getService(UUID authId, UUID organizationId, UUID serviceId) {
        membershipGuard.requireActiveMember(organizationId, authId);
        ServiceEntity entity = serviceRepository.findByIdAndOrganizationId(serviceId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found"));

        return toResponse(entity);
    }

    @Override
    @Transactional
    public ServiceResponse createService(UUID authId, UUID organizationId, CreateServiceRequest request) {
        membershipGuard.requireOwner(organizationId, authId);

        Instant now = Instant.now(clock);
        ServiceEntity entity = new ServiceEntity(
                UUID.randomUUID(),
                organizationId,
                request.name(),
                request.description(),
                null,
                request.priceCents(),
                request.currency(),
                request.durationMinutes(),
                true,
                now,
                now
        );

        ServiceEntity saved = serviceRepository.save(entity);
        return toResponse(saved);
    }

    @Override
    @Transactional
    public ServiceResponse updateService(UUID authId, UUID organizationId, UUID serviceId, UpdateServiceRequest request) {
        membershipGuard.requireOwner(organizationId, authId);

        ServiceEntity entity = serviceRepository.findByIdAndOrganizationIdForUpdate(serviceId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found"));

        entity.setName(request.name());
        entity.setDescription(request.description());
        entity.setPriceCents(request.priceCents());
        entity.setCurrency(request.currency());
        entity.setDurationMinutes(request.durationMinutes());
        entity.setUpdatedAt(Instant.now(clock));

        ServiceEntity saved = serviceRepository.save(entity);
        return toResponse(saved);
    }

    @Override
    @Transactional
    public void deactivateService(UUID authId, UUID organizationId, UUID serviceId) {
        membershipGuard.requireOwner(organizationId, authId);

        // 1. Lock service
        ServiceEntity entity = serviceRepository.findByIdAndOrganizationIdForUpdate(serviceId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found"));

        entity.setIsActive(false);
        entity.setUpdatedAt(Instant.now(clock));
        serviceRepository.save(entity);

        // 2. Cascade deactivation to associated professionals that lose their last active service
        cascadeDeactivateImpactedProfessionals(organizationId, serviceId);
    }

    @Override
    @Transactional
    public ServiceResponse updateServiceStatus(UUID authId, UUID organizationId, UUID serviceId, UpdateServiceStatusRequest request) {
        membershipGuard.requireOwner(organizationId, authId);

        // 1. Lock service
        ServiceEntity entity = serviceRepository.findByIdAndOrganizationIdForUpdate(serviceId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found"));

        entity.setIsActive(request.isActive());
        entity.setUpdatedAt(Instant.now(clock));
        ServiceEntity saved = serviceRepository.save(entity);

        // 2. If deactivated, cascade deactivation to associated professionals that lose their last active service
        if (!Boolean.TRUE.equals(request.isActive())) {
            cascadeDeactivateImpactedProfessionals(organizationId, serviceId);
        }

        return toResponse(saved);
    }

    private void cascadeDeactivateImpactedProfessionals(UUID organizationId, UUID serviceId) {
        // Query impacted professionals
        List<UUID> impactedProfIds = professionalServiceRepository
                .findProfessionalIdsByServiceIdAndOrganizationId(serviceId, organizationId);

        // Lock impacted professionals in deterministic order (UUID ASC) to prevent deadlocks
        List<UUID> sortedProfIds = impactedProfIds.stream().sorted().toList();
        for (UUID profId : sortedProfIds) {
            professionalRepository.findByIdAndOrganizationIdForUpdate(profId, organizationId).ifPresent(prof -> {
                if (prof.isActive()) {
                    boolean hasOtherActiveService = professionalServiceRepository
                            .hasActiveServiceAssociated(profId, organizationId);
                    if (!hasOtherActiveService) {
                        log.info("Cascading automatic deactivation to professional {} (lost last active service)", profId);
                        prof.setActive(false);
                        prof.setUpdatedAt(Instant.now(clock));
                        professionalRepository.save(prof);
                    }
                }
            });
        }
    }

    @Override
    @Transactional
    public ServiceResponse uploadServiceImage(UUID authId, UUID organizationId, UUID serviceId,
                                              byte[] imageBytes, String declaredContentType) {
        membershipGuard.requireOwner(organizationId, authId);

        // 1. Validate effective size
        if (imageBytes == null || imageBytes.length == 0) {
            throw new BusinessRuleException("Image file cannot be empty");
        }
        if (imageBytes.length > MAX_IMAGE_SIZE) {
            throw new BusinessRuleException("Image file exceeds maximum allowed size of 2 MB");
        }

        // 2. Validate magic bytes and determine real extension & content type
        ImageFormat format = detectImageFormat(imageBytes);
        if (format == null) {
            throw new BusinessRuleException("Unsupported image format. Allowed formats: JPEG, PNG, WebP");
        }

        // 3. Lock service entity
        ServiceEntity entity = serviceRepository.findByIdAndOrganizationIdForUpdate(serviceId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Service not found"));

        String oldImageUrl = entity.getImageUrl();
        String oldImagePath = storageService.extractPathFromUrl(BUCKET_NAME, oldImageUrl);

        // 4. Upload new image
        String newFileName = UUID.randomUUID() + "." + format.extension;
        String newFilePath = String.format("%s/%s/%s", organizationId, serviceId, newFileName);

        String newPublicUrl = storageService.uploadFile(
                BUCKET_NAME,
                newFilePath,
                new ByteArrayInputStream(imageBytes),
                format.mimeType,
                imageBytes.length
        );

        // 5. Register transaction synchronizations
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    if (oldImagePath != null && !oldImagePath.isBlank()) {
                        log.info("Deleting replaced image from storage: {}", oldImagePath);
                        storageService.deleteFileQuietly(BUCKET_NAME, oldImagePath);
                    }
                }

                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        log.warn("Rolling back storage upload due to transaction rollback: {}", newFilePath);
                        storageService.deleteFileQuietly(BUCKET_NAME, newFilePath);
                    }
                }
            });
        }

        // 6. Update database record
        entity.setImageUrl(newPublicUrl);
        entity.setUpdatedAt(Instant.now(clock));
        ServiceEntity saved = serviceRepository.save(entity);

        return toResponse(saved);
    }

    private ServiceResponse toResponse(ServiceEntity entity) {
        return new ServiceResponse(
                entity.getId(),
                entity.getOrganizationId(),
                entity.getName(),
                entity.getDescription(),
                entity.getImageUrl(),
                entity.getPriceCents(),
                entity.getCurrency(),
                entity.getDurationMinutes(),
                entity.getIsActive(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    public static ImageFormat detectImageFormat(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            return null;
        }

        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return new ImageFormat("image/jpeg", "jpg");
        }

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((bytes[0] & 0xFF) == 0x89 && (bytes[1] & 0xFF) == 0x50 &&
            (bytes[2] & 0xFF) == 0x4E && (bytes[3] & 0xFF) == 0x47 &&
            (bytes[4] & 0xFF) == 0x0D && (bytes[5] & 0xFF) == 0x0A &&
            (bytes[6] & 0xFF) == 0x1A && (bytes[7] & 0xFF) == 0x0A) {
            return new ImageFormat("image/png", "png");
        }

        // WebP: RIFF (bytes 0..3) ... WEBP (bytes 8..11)
        if ((bytes[0] & 0xFF) == 0x52 && (bytes[1] & 0xFF) == 0x49 &&
            (bytes[2] & 0xFF) == 0x46 && (bytes[3] & 0xFF) == 0x46 &&
            (bytes[8] & 0xFF) == 0x57 && (bytes[9] & 0xFF) == 0x45 &&
            (bytes[10] & 0xFF) == 0x42 && (bytes[11] & 0xFF) == 0x50) {
            return new ImageFormat("image/webp", "webp");
        }

        return null;
    }

    public record ImageFormat(String mimeType, String extension) {}
}
