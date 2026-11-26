package com.smartschedule.backend.shared.seed;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "seed_metadata")
public class SeedMetadataEntity {

    @EmbeddedId
    private SeedMetadataId id;

    @Column(name = "seed_tag", length = 50, nullable = false)
    private String seedTag;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public SeedMetadataEntity() {}

    public SeedMetadataEntity(SeedMetadataId id, String seedTag, Instant createdAt) {
        this.id = id;
        this.seedTag = seedTag;
        this.createdAt = createdAt;
    }

    public SeedMetadataEntity(String entityType, java.util.UUID entityId, String seedTag, Instant createdAt) {
        this.id = new SeedMetadataId(entityType, entityId);
        this.seedTag = seedTag;
        this.createdAt = createdAt;
    }

    public SeedMetadataId getId() {
        return id;
    }

    public String getSeedTag() {
        return seedTag;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
