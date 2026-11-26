package com.smartschedule.backend.catalog.service;

import com.smartschedule.backend.catalog.dto.ProfessionalResponse;
import com.smartschedule.backend.catalog.dto.SyncProfessionalServicesRequest;
import com.smartschedule.backend.catalog.dto.UpdateProfessionalRequest;
import java.util.List;
import java.util.UUID;

public interface ProfessionalCatalogService {

    List<ProfessionalResponse> listProfessionals(UUID authId, UUID organizationId);

    ProfessionalResponse getProfessional(UUID authId, UUID organizationId, UUID professionalId);

    ProfessionalResponse updateProfessional(UUID authId, UUID organizationId, UUID professionalId, UpdateProfessionalRequest request);

    ProfessionalResponse syncServices(UUID authId, UUID organizationId, UUID professionalId, SyncProfessionalServicesRequest request);
}
