package com.smartschedule.backend.organization.service;

import com.smartschedule.backend.organization.exception.SlugAlreadyTakenException;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class SlugService {

    private static final Set<String> RESERVED_SLUGS = Set.of(
        "login", "panel", "api", "meus-agendamentos", "offline",
        "admin", "empresa", "auth", "callback", "settings", "profile"
    );

    private static final int MAX_BASE_SLUG_LENGTH = 85;

    private final OrganizationRepository organizationRepository;

    public SlugService(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    public String generateBaseSlug(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Nome da organização inválido para geração de slug");
        }

        // Normalize diacritics
        String normalized = Normalizer.normalize(name.trim(), Normalizer.Form.NFD);
        normalized = normalized.replaceAll("\\p{M}", "");

        // Convert to lowercase
        normalized = normalized.toLowerCase(Locale.ROOT);

        // Replace non-alphanumeric with hyphen
        normalized = normalized.replaceAll("[^a-z0-9]", "-");

        // Collapse multiple hyphens
        normalized = normalized.replaceAll("-+", "-");

        // Trim hyphens from extremities
        normalized = normalized.replaceAll("^-|-$", "");

        if (normalized.isBlank()) {
            throw new IllegalArgumentException("Nome da organização inválido para geração de slug");
        }

        // Truncate to maximum 85 chars to leave room for numerical suffixes
        if (normalized.length() > MAX_BASE_SLUG_LENGTH) {
            normalized = normalized.substring(0, MAX_BASE_SLUG_LENGTH);
            normalized = normalized.replaceAll("-$", "");
        }

        return normalized;
    }

    public boolean isReserved(String slug) {
        return RESERVED_SLUGS.contains(slug);
    }

    public String findAvailableSlug(String baseSlug) {
        if (isReserved(baseSlug)) {
            // Reserved slugs must use a suffix from the start
            return findAvailableSuffixedSlug(baseSlug);
        }

        if (!organizationRepository.existsBySlug(baseSlug)) {
            return baseSlug;
        }

        return findAvailableSuffixedSlug(baseSlug);
    }

    private String findAvailableSuffixedSlug(String baseSlug) {
        for (int i = 2; i <= 10; i++) {
            String candidate = baseSlug + "-" + i;
            if (!isReserved(candidate) && !organizationRepository.existsBySlug(candidate)) {
                return candidate;
            }
        }
        throw new SlugAlreadyTakenException("Could not find an available slug after 10 attempts");
    }
}
