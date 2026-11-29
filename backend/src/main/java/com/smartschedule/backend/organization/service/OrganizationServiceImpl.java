package com.smartschedule.backend.organization.service;

import com.smartschedule.backend.catalog.service.StorageService;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.common.security.MembershipGuard;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.dto.CreateOrganizationRequest;
import com.smartschedule.backend.organization.dto.InviteMemberRequest;
import com.smartschedule.backend.organization.dto.MemberResponse;
import com.smartschedule.backend.organization.dto.OrganizationResponse;
import com.smartschedule.backend.organization.dto.UpdateOrganizationRequest;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.MembershipId;
import com.smartschedule.backend.organization.entity.OrganizationEntity;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.exception.MembershipNotFoundException;
import com.smartschedule.backend.organization.exception.SlugAlreadyTakenException;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.postgresql.util.PSQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class OrganizationServiceImpl implements OrganizationService {

    private static final Logger log = LoggerFactory.getLogger(OrganizationServiceImpl.class);
    private static final String BUCKET_NAME = "organization-assets";
    private static final long MAX_FILE_SIZE = 2 * 1024 * 1024; // 2 MB

    private final OrganizationRepository organizationRepository;
    private final MembershipRepository membershipRepository;
    private final ProfessionalRepository professionalRepository;
    private final UserRepository userRepository;
    private final OrganizationTxService txService;
    private final SlugService slugService;
    private final MembershipGuard membershipGuard;
    private final StorageService storageService;
    private final Clock clock;

    public OrganizationServiceImpl(OrganizationRepository organizationRepository,
                                  MembershipRepository membershipRepository,
                                  ProfessionalRepository professionalRepository,
                                  UserRepository userRepository,
                                  OrganizationTxService txService,
                                  SlugService slugService,
                                  MembershipGuard membershipGuard,
                                  StorageService storageService,
                                  Clock clock) {
        this.organizationRepository = organizationRepository;
        this.membershipRepository = membershipRepository;
        this.professionalRepository = professionalRepository;
        this.userRepository = userRepository;
        this.txService = txService;
        this.slugService = slugService;
        this.membershipGuard = membershipGuard;
        this.storageService = storageService;
        this.clock = clock;
    }

    @Override
    public OrganizationResponse createOrganization(UUID authId, CreateOrganizationRequest request) {
        UserEntity ownerUser = userRepository.findByAuthId(authId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String baseSlug = slugService.generateBaseSlug(request.name());
        Instant now = Instant.now(clock);
        int cancellationNoticeHours = request.cancellationNoticeHours() != null ? request.cancellationNoticeHours() : 2;

        // Try candidate slugs up to 10 attempts
        for (int attempt = 1; attempt <= 10; attempt++) {
            String candidateSlug = (attempt == 1 && !slugService.isReserved(baseSlug))
                ? baseSlug
                : baseSlug + "-" + (attempt == 1 ? 2 : attempt);

            if (slugService.isReserved(candidateSlug)) {
                continue;
            }

            try {
                UUID orgId = UUID.randomUUID();
                OrganizationEntity createdOrg = txService.tryCreateOrganization(
                    orgId,
                    request.name().trim(),
                    candidateSlug,
                    request.logoUrl(),
                    request.coverUrl(),
                    request.addressText(),
                    request.contactPhone(),
                    cancellationNoticeHours,
                    ownerUser.getId(),
                    now
                );
                return OrganizationResponse.fromEntity(createdOrg, MemberRole.OWNER);
            } catch (DataIntegrityViolationException ex) {
                if (isSlugUniqueViolation(ex)) {
                    // Retry with next suffix
                    continue;
                }
                throw ex; // Re-throw other integrity issues
            }
        }

        throw new SlugAlreadyTakenException("Could not find an available slug after 10 attempts");
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrganizationResponse> getUserOrganizations(UUID authId) {
        UserEntity user = userRepository.findByAuthId(authId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        List<MembershipEntity> memberships = membershipRepository.findActiveMembershipsByUserId(user.getId());

        return memberships.stream()
            .map(m -> {
                OrganizationEntity org = organizationRepository.findById(m.getOrganizationId()).orElse(null);
                return org != null ? OrganizationResponse.fromEntity(org, m.getRole()) : null;
            })
            .filter(org -> org != null)
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public OrganizationResponse getOrganization(UUID authId, UUID organizationId) {
        MembershipEntity membership = membershipGuard.requireActiveMember(organizationId, authId);
        OrganizationEntity org = organizationRepository.findById(organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        return OrganizationResponse.fromEntity(org, membership.getRole());
    }

    @Override
    @Transactional
    public OrganizationResponse updateOrganization(UUID authId, UUID organizationId, UpdateOrganizationRequest request) {
        membershipGuard.requireOwner(organizationId, authId);

        OrganizationEntity org = organizationRepository.findById(organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        if (request.name() != null && !request.name().isBlank()) {
            org.setName(request.name().trim());
        }
        if (request.logoUrl() != null) {
            org.setLogoUrl(request.logoUrl());
        }
        if (request.coverUrl() != null) {
            org.setCoverUrl(request.coverUrl());
        }
        if (request.addressText() != null) {
            org.setAddressText(request.addressText());
        }
        if (request.contactPhone() != null) {
            org.setContactPhone(request.contactPhone());
        }
        if (request.primaryColor() != null && !request.primaryColor().isBlank()) {
            org.setPrimaryColor(request.primaryColor().trim());
        }
        if (request.themeMode() != null && !request.themeMode().isBlank()) {
            String normalizedTheme = request.themeMode().trim().toLowerCase(Locale.ROOT);
            if (!normalizedTheme.equals("light") && !normalizedTheme.equals("dark")) {
                throw new BusinessRuleException("Theme mode must be 'light' or 'dark'");
            }
            org.setThemeMode(normalizedTheme);
        }
        if (request.cancellationNoticeHours() != null) {
            if (request.cancellationNoticeHours() < 0) {
                throw new BusinessRuleException("Horas de antecedência para cancelamento devem ser positivas");
            }
            org.setCancellationNoticeHours(request.cancellationNoticeHours());
        }
        org.setUpdatedAt(Instant.now(clock));

        OrganizationEntity saved = organizationRepository.save(org);
        return OrganizationResponse.fromEntity(saved, MemberRole.OWNER);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MemberResponse> getOrganizationMembers(UUID authId, UUID organizationId) {
        membershipGuard.requireActiveMember(organizationId, authId);

        List<MembershipEntity> memberships = membershipRepository.findActiveMembershipsByOrganizationId(organizationId);

        return memberships.stream().map(m -> {
            UserEntity user = userRepository.findById(m.getUserId()).orElse(null);
            return new MemberResponse(
                organizationId,
                m.getUserId(),
                user != null ? user.getEmail() : null,
                user != null ? user.getName() : null,
                user != null ? user.getAvatarUrl() : null,
                m.getRole(),
                m.isActive(),
                m.getCreatedAt()
            );
        }).toList();
    }

    @Override
    @Transactional
    public MemberResponse inviteMember(UUID authId, UUID organizationId, InviteMemberRequest request) {
        membershipGuard.requireOwner(organizationId, authId);

        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        Instant now = Instant.now(clock);

        // 1. Find or create pre-registered user
        UserEntity user = userRepository.findByEmail(normalizedEmail).orElseGet(() -> {
            UserEntity newUser = new UserEntity(
                UUID.randomUUID(),
                null,
                normalizedEmail,
                normalizedEmail, // provisional name
                null,
                null,
                now,
                now
            );
            return userRepository.save(newUser);
        });

        // 2. Check if already active member
        MembershipId membershipId = new MembershipId(organizationId, user.getId());
        Optional<MembershipEntity> existingMembership = membershipRepository.findById(membershipId);

        if (existingMembership.isPresent() && existingMembership.get().isActive()) {
            throw new BusinessRuleException("User is already an active member of this organization");
        }

        MembershipEntity membership = existingMembership.orElseGet(() -> new MembershipEntity(
            membershipId,
            MemberRole.COLLABORATOR,
            true,
            now
        ));

        membership.setActive(true);
        membership.setRole(MemberRole.COLLABORATOR);
        membershipRepository.save(membership);

        // 3. Ensure professional profile exists and is active
        Optional<ProfessionalEntity> existingProf = professionalRepository.findByOrganizationIdAndUserId(organizationId, user.getId());
        if (existingProf.isEmpty()) {
            ProfessionalEntity professional = new ProfessionalEntity(
                UUID.randomUUID(),
                organizationId,
                user.getId(),
                null,
                false,
                now,
                now
            );
            professionalRepository.save(professional);
        } else {
            ProfessionalEntity professional = existingProf.get();
            if (!professional.isActive()) {
                professional.setActive(true);
                professional.setUpdatedAt(now);
                professionalRepository.save(professional);
            }
        }

        return new MemberResponse(
            organizationId,
            user.getId(),
            user.getEmail(),
            user.getName(),
            user.getAvatarUrl(),
            MemberRole.COLLABORATOR,
            true,
            membership.getCreatedAt()
        );
    }

    @Override
    @Transactional
    public void deactivateMember(UUID authId, UUID organizationId, UUID targetUserId) {
        // 1. Acquire exclusive pessimistic write lock on the organization first
        organizationRepository.findByIdForUpdate(organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        // 2. Verify that the requester is still an active OWNER after acquiring lock
        MembershipEntity requester = membershipGuard.requireOwner(organizationId, authId);

        // 3. Load target member
        MembershipEntity target = membershipRepository.findById(new MembershipId(organizationId, targetUserId))
            .filter(MembershipEntity::isActive)
            .orElseThrow(() -> new MembershipNotFoundException("Active member not found in this organization"));

        // 4. Prevent self-deactivation
        if (requester.getUserId().equals(targetUserId)) {
            throw new BusinessRuleException("Um proprietário não pode se autodesativar");
        }

        // 5. If target is OWNER, ensure at least one active OWNER remains
        if (target.getRole() == MemberRole.OWNER) {
            long activeOwners = membershipRepository.countByOrganizationIdAndRoleAndIsActiveTrue(organizationId, MemberRole.OWNER);
            if (activeOwners <= 1) {
                throw new BusinessRuleException("A organização deve ter ao menos um proprietário ativo");
            }
        }

        // 6. Lock professional under tenant-scoped pessimistic lock before mutating (Org -> Prof global order)
        ProfessionalEntity professional = professionalRepository.findByOrganizationIdAndUserId(organizationId, targetUserId)
            .flatMap(p -> professionalRepository.findByIdAndOrganizationIdForUpdate(p.getId(), organizationId))
            .orElse(null);

        // 7. Deactivate member and professional atomically in the same transaction
        target.setActive(false);
        membershipRepository.save(target);

        if (professional != null) {
            professional.setActive(false);
            professional.setUpdatedAt(Instant.now(clock));
            professionalRepository.save(professional);
        }
    }

    private boolean isSlugUniqueViolation(DataIntegrityViolationException ex) {
        Throwable cause = ex.getCause();
        while (cause != null) {
            if (cause instanceof PSQLException psql && "23505".equals(psql.getSQLState())) {
                String message = psql.getMessage();
                if (message != null && (message.contains("organizations_slug") || message.contains("uq_organizations_slug") || message.contains("slug"))) {
                    return true;
                }
            }
            cause = cause.getCause();
        }
        return false;
    }

    @Override
    @Transactional
    public OrganizationResponse uploadOrganizationLogo(UUID authId, UUID organizationId, byte[] imageBytes, String contentType) {
        membershipGuard.requireOwner(organizationId, authId);
        return uploadOrganizationAsset(organizationId, imageBytes, contentType, true);
    }

    @Override
    @Transactional
    public OrganizationResponse uploadOrganizationCover(UUID authId, UUID organizationId, byte[] imageBytes, String contentType) {
        membershipGuard.requireOwner(organizationId, authId);
        return uploadOrganizationAsset(organizationId, imageBytes, contentType, false);
    }

    private OrganizationResponse uploadOrganizationAsset(UUID organizationId, byte[] imageBytes, String contentType, boolean isLogo) {
        if (imageBytes == null || imageBytes.length == 0) {
            throw new BusinessRuleException("Image file must not be empty");
        }
        if (imageBytes.length > MAX_FILE_SIZE) {
            throw new BusinessRuleException("Image file exceeds maximum allowed size of 2 MB");
        }

        ImageFormat format = detectAndValidateImageFormat(imageBytes, contentType);

        OrganizationEntity org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        String oldUrl = isLogo ? org.getLogoUrl() : org.getCoverUrl();
        String oldPath = storageService.extractPathFromUrl(BUCKET_NAME, oldUrl);

        String assetType = isLogo ? "logo" : "cover";
        String newFileName = assetType + "-" + UUID.randomUUID() + "." + format.extension;
        String newFilePath = String.format("%s/%s", organizationId, newFileName);

        String newPublicUrl = storageService.uploadFile(
                BUCKET_NAME,
                newFilePath,
                new ByteArrayInputStream(imageBytes),
                format.mimeType,
                imageBytes.length
        );

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    if (oldPath != null && !oldPath.isBlank()) {
                        log.info("Deleting replaced organization {} from storage: {}", assetType, oldPath);
                        storageService.deleteFileQuietly(BUCKET_NAME, oldPath);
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

        if (isLogo) {
            org.setLogoUrl(newPublicUrl);
        } else {
            org.setCoverUrl(newPublicUrl);
        }
        org.setUpdatedAt(Instant.now(clock));
        OrganizationEntity saved = organizationRepository.save(org);

        return OrganizationResponse.fromEntity(saved, MemberRole.OWNER);
    }

    private ImageFormat detectAndValidateImageFormat(byte[] bytes, String declaredContentType) {
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A) {
            return new ImageFormat("image/png", "png");
        }

        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF) {
            return new ImageFormat("image/jpeg", "jpg");
        }

        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return new ImageFormat("image/webp", "webp");
        }

        throw new BusinessRuleException(
                "Unsupported image format. Allowed formats: JPEG, PNG, WebP"
        );
    }

    private record ImageFormat(String mimeType, String extension) {}
}
