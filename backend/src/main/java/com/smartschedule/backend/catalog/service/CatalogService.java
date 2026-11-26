package com.smartschedule.backend.catalog.service;

import com.smartschedule.backend.catalog.dto.CreateServiceRequest;
import com.smartschedule.backend.catalog.dto.ServiceResponse;
import com.smartschedule.backend.catalog.dto.UpdateServiceRequest;
import com.smartschedule.backend.catalog.dto.UpdateServiceStatusRequest;
import java.io.InputStream;
import java.util.List;
import java.util.UUID;

public interface CatalogService {

    List<ServiceResponse> listServices(UUID authId, UUID organizationId, boolean activeOnly);

    ServiceResponse getService(UUID authId, UUID organizationId, UUID serviceId);

    ServiceResponse createService(UUID authId, UUID organizationId, CreateServiceRequest request);

    ServiceResponse updateService(UUID authId, UUID organizationId, UUID serviceId, UpdateServiceRequest request);

    void deactivateService(UUID authId, UUID organizationId, UUID serviceId);

    ServiceResponse updateServiceStatus(UUID authId, UUID organizationId, UUID serviceId, UpdateServiceStatusRequest request);

    ServiceResponse uploadServiceImage(UUID authId, UUID organizationId, UUID serviceId,
                                       byte[] imageBytes, String declaredContentType);
}
