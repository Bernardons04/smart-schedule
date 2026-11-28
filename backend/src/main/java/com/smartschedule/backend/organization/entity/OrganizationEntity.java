package com.smartschedule.backend.organization.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "organizations")
public class OrganizationEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "slug", nullable = false, unique = true, updatable = false)
    private String slug;

    @Column(name = "logo_url")
    private String logoUrl;

    @Column(name = "cover_url")
    private String coverUrl;

    @Column(name = "address_text")
    private String addressText;

    @Column(name = "contact_phone")
    private String contactPhone;

    @Column(name = "cancellation_notice_hours", nullable = false)
    private int cancellationNoticeHours = 2;

    @Column(name = "primary_color", nullable = false)
    private String primaryColor = "#0F5257";

    @Column(name = "theme_mode", nullable = false)
    private String themeMode = "dark";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public OrganizationEntity() {}

    public OrganizationEntity(UUID id, String name, String slug, String logoUrl, String coverUrl,
                              String addressText, String contactPhone, int cancellationNoticeHours,
                              String primaryColor, String themeMode,
                              Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.name = name;
        this.slug = slug;
        this.logoUrl = logoUrl;
        this.coverUrl = coverUrl;
        this.addressText = addressText;
        this.contactPhone = contactPhone;
        this.cancellationNoticeHours = cancellationNoticeHours;
        this.primaryColor = primaryColor != null ? primaryColor : "#0F5257";
        this.themeMode = themeMode != null ? themeMode : "dark";
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public OrganizationEntity(UUID id, String name, String slug, String logoUrl, String coverUrl,
                              String addressText, String contactPhone, int cancellationNoticeHours,
                              Instant createdAt, Instant updatedAt) {
        this(id, name, slug, logoUrl, coverUrl, addressText, contactPhone, cancellationNoticeHours,
             "#0F5257", "dark", createdAt, updatedAt);
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public void setLogoUrl(String logoUrl) {
        this.logoUrl = logoUrl;
    }

    public String getCoverUrl() {
        return coverUrl;
    }

    public void setCoverUrl(String coverUrl) {
        this.coverUrl = coverUrl;
    }

    public String getAddressText() {
        return addressText;
    }

    public void setAddressText(String addressText) {
        this.addressText = addressText;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public void setContactPhone(String contactPhone) {
        this.contactPhone = contactPhone;
    }

    public int getCancellationNoticeHours() {
        return cancellationNoticeHours;
    }

    public void setCancellationNoticeHours(int cancellationNoticeHours) {
        this.cancellationNoticeHours = cancellationNoticeHours;
    }

    public String getPrimaryColor() {
        return primaryColor;
    }

    public void setPrimaryColor(String primaryColor) {
        this.primaryColor = primaryColor;
    }

    public String getThemeMode() {
        return themeMode;
    }

    public void setThemeMode(String themeMode) {
        this.themeMode = themeMode;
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
}
