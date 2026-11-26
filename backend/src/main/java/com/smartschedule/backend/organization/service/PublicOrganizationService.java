package com.smartschedule.backend.organization.service;

import com.smartschedule.backend.organization.dto.PublicOrganizationResponse;

public interface PublicOrganizationService {

    PublicOrganizationResponse getPublicOrganizationBySlug(String slug);
}
