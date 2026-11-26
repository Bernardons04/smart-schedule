package com.smartschedule.backend.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "bookings")
public class BookingEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "professional_id", nullable = false, updatable = false)
    private UUID professionalId;

    @Column(name = "service_id", nullable = false, updatable = false)
    private UUID serviceId;

    @Column(name = "customer_user_id", nullable = false, updatable = false)
    private UUID customerUserId;

    @Column(name = "start_time", nullable = false)
    private Instant startTime;

    @Column(name = "end_time", nullable = false)
    private Instant endTime;

    @Column(name = "price_cents_snapshot", nullable = false, updatable = false)
    private Integer priceCentsSnapshot;

    @Column(name = "service_name_snapshot", nullable = false, updatable = false)
    private String serviceNameSnapshot;

    @Column(name = "duration_minutes_snapshot", nullable = false, updatable = false)
    private Integer durationMinutesSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private BookingStatus status;

    @Column(name = "canceled_at")
    private Instant canceledAt;

    @Column(name = "canceled_by_user_id")
    private UUID canceledByUserId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public BookingEntity() {}

    public BookingEntity(UUID id, UUID organizationId, UUID professionalId, UUID serviceId,
                         UUID customerUserId, Instant startTime, Instant endTime,
                         Integer priceCentsSnapshot, String serviceNameSnapshot,
                         Integer durationMinutesSnapshot, BookingStatus status,
                         Instant canceledAt, UUID canceledByUserId,
                         Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.organizationId = organizationId;
        this.professionalId = professionalId;
        this.serviceId = serviceId;
        this.customerUserId = customerUserId;
        this.startTime = startTime;
        this.endTime = endTime;
        this.priceCentsSnapshot = priceCentsSnapshot;
        this.serviceNameSnapshot = serviceNameSnapshot;
        this.durationMinutesSnapshot = durationMinutesSnapshot;
        this.status = status;
        this.canceledAt = canceledAt;
        this.canceledByUserId = canceledByUserId;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public void setOrganizationId(UUID organizationId) {
        this.organizationId = organizationId;
    }

    public UUID getProfessionalId() {
        return professionalId;
    }

    public void setProfessionalId(UUID professionalId) {
        this.professionalId = professionalId;
    }

    public UUID getServiceId() {
        return serviceId;
    }

    public void setServiceId(UUID serviceId) {
        this.serviceId = serviceId;
    }

    public UUID getCustomerUserId() {
        return customerUserId;
    }

    public void setCustomerUserId(UUID customerUserId) {
        this.customerUserId = customerUserId;
    }

    public Instant getStartTime() {
        return startTime;
    }

    public void setStartTime(Instant startTime) {
        this.startTime = startTime;
    }

    public Instant getEndTime() {
        return endTime;
    }

    public void setEndTime(Instant endTime) {
        this.endTime = endTime;
    }

    public Integer getPriceCentsSnapshot() {
        return priceCentsSnapshot;
    }

    public void setPriceCentsSnapshot(Integer priceCentsSnapshot) {
        this.priceCentsSnapshot = priceCentsSnapshot;
    }

    public String getServiceNameSnapshot() {
        return serviceNameSnapshot;
    }

    public void setServiceNameSnapshot(String serviceNameSnapshot) {
        this.serviceNameSnapshot = serviceNameSnapshot;
    }

    public Integer getDurationMinutesSnapshot() {
        return durationMinutesSnapshot;
    }

    public void setDurationMinutesSnapshot(Integer durationMinutesSnapshot) {
        this.durationMinutesSnapshot = durationMinutesSnapshot;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public void setStatus(BookingStatus status) {
        this.status = status;
    }

    public Instant getCanceledAt() {
        return canceledAt;
    }

    public void setCanceledAt(Instant canceledAt) {
        this.canceledAt = canceledAt;
    }

    public UUID getCanceledByUserId() {
        return canceledByUserId;
    }

    public void setCanceledByUserId(UUID canceledByUserId) {
        this.canceledByUserId = canceledByUserId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BookingEntity that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
