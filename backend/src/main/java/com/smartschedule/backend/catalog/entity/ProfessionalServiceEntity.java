package com.smartschedule.backend.catalog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "professional_services")
@IdClass(ProfessionalServiceId.class)
public class ProfessionalServiceEntity {

    @Id
    @Column(name = "professional_id", nullable = false)
    private UUID professionalId;

    @Id
    @Column(name = "service_id", nullable = false)
    private UUID serviceId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public ProfessionalServiceEntity() {}

    public ProfessionalServiceEntity(UUID professionalId, UUID serviceId, UUID organizationId, Instant createdAt) {
        this.professionalId = professionalId;
        this.serviceId = serviceId;
        this.organizationId = organizationId;
        this.createdAt = createdAt;
    }

    public UUID getProfessionalId() {
        return professionalId;
    }

    public UUID getServiceId() {
        return serviceId;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
