package com.smartschedule.backend.catalog.dto;

import java.util.List;
import java.util.UUID;

public record SyncProfessionalServicesRequest(
    List<UUID> serviceIds
) {
    public SyncProfessionalServicesRequest {
        if (serviceIds == null) {
            serviceIds = List.of();
        }
    }
}
