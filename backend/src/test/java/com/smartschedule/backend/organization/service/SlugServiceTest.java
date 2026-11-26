package com.smartschedule.backend.organization.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.smartschedule.backend.organization.exception.SlugAlreadyTakenException;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SlugServiceTest {

    @Mock
    private OrganizationRepository organizationRepository;

    private SlugService slugService;

    @BeforeEach
    void setUp() {
        slugService = new SlugService(organizationRepository);
    }

    @Test
    void shouldGenerateValidBaseSlugFromSpecialCharsAndAccents() {
        String slug = slugService.generateBaseSlug("Barbearia & Salão São Paulo!");
        assertEquals("barbearia-salao-sao-paulo", slug);
    }

    @Test
    void shouldAcceptShortSlugLikeAB() {
        String slug = slugService.generateBaseSlug("AB");
        assertEquals("ab", slug);
    }

    @Test
    void shouldThrowExceptionWhenNameHasNoAlphanumericChars() {
        assertThrows(IllegalArgumentException.class, () -> slugService.generateBaseSlug("!@#$%"));
        assertThrows(IllegalArgumentException.class, () -> slugService.generateBaseSlug("   "));
        assertThrows(IllegalArgumentException.class, () -> slugService.generateBaseSlug(null));
    }

    @Test
    void shouldTruncateBaseSlugTo85CharsMax() {
        String longName = "A".repeat(120);
        String slug = slugService.generateBaseSlug(longName);
        assertEquals(85, slug.length());
        assertTrue(slug.matches("^[a-z0-9]([a-z0-9-]{0,98}[a-z0-9])?$"));
    }

    @Test
    void shouldDetectReservedSlugs() {
        assertTrue(slugService.isReserved("login"));
        assertTrue(slugService.isReserved("panel"));
        assertTrue(slugService.isReserved("api"));
        assertFalse(slugService.isReserved("barbearia"));
    }

    @Test
    void shouldReturnBaseSlugWhenAvailableAndNotReserved() {
        when(organizationRepository.existsBySlug("barbearia")).thenReturn(false);
        String slug = slugService.findAvailableSlug("barbearia");
        assertEquals("barbearia", slug);
    }

    @Test
    void shouldAddNumericSuffixWhenBaseSlugExists() {
        when(organizationRepository.existsBySlug("barbearia")).thenReturn(true);
        when(organizationRepository.existsBySlug("barbearia-2")).thenReturn(false);

        String slug = slugService.findAvailableSlug("barbearia");
        assertEquals("barbearia-2", slug);
    }

    @Test
    void shouldAddNumericSuffixWhenBaseSlugIsReserved() {
        when(organizationRepository.existsBySlug("login-2")).thenReturn(false);

        String slug = slugService.findAvailableSlug("login");
        assertEquals("login-2", slug);
    }

    @Test
    void shouldThrowSlugAlreadyTakenExceptionWhen10AttemptsExhausted() {
        when(organizationRepository.existsBySlug("barbearia")).thenReturn(true);
        for (int i = 2; i <= 10; i++) {
            when(organizationRepository.existsBySlug("barbearia-" + i)).thenReturn(true);
        }

        assertThrows(SlugAlreadyTakenException.class, () -> slugService.findAvailableSlug("barbearia"));
    }
}
