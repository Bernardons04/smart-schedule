package com.smartschedule.backend.catalog.entity;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class ProfessionalServiceId implements Serializable {

    private UUID professionalId;
    private UUID serviceId;

    public ProfessionalServiceId() {}

    public ProfessionalServiceId(UUID professionalId, UUID serviceId) {
        this.professionalId = professionalId;
        this.serviceId = serviceId;
    }

    public UUID getProfessionalId() {
        return professionalId;
    }

    public UUID getServiceId() {
        return serviceId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ProfessionalServiceId that = (ProfessionalServiceId) o;
        return Objects.equals(professionalId, that.professionalId) &&
               Objects.equals(serviceId, that.serviceId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(professionalId, serviceId);
    }
}
