package com.smartschedule.backend.shared.seed;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SeedMetadataRepository extends JpaRepository<SeedMetadataEntity, SeedMetadataId> {

    Optional<SeedMetadataEntity> findByIdEntityTypeAndIdEntityId(String entityType, UUID entityId);

    List<SeedMetadataEntity> findAllBySeedTag(String seedTag);

    boolean existsByIdEntityTypeAndIdEntityIdAndSeedTag(String entityType, UUID entityId, String seedTag);

    void deleteAllBySeedTag(String seedTag);
}
