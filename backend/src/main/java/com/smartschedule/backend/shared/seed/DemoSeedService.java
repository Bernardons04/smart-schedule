package com.smartschedule.backend.shared.seed;

import java.util.UUID;

public interface DemoSeedService {

    UUID DEMO_ORG_ID = UUID.fromString("00000000-0000-4000-a000-000000000001");
    String DEMO_SLUG = "demo-barbearia-vintage";
    String SEED_TAG = "VINTAGE_BARBER_DEMO";

    /**
     * Executes the idempotent seed for the demo organization.
     * Validates owner email existence and authenticated status (auth_id not null).
     * Validates provenance of existing records before teardown.
     * Generates exactly 150 calibrated bookings.
     *
     * @param ownerEmail the email of the pre-existing authenticated user who will own the demo org
     */
    void seed(String ownerEmail);
}
