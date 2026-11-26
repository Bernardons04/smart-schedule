package com.smartschedule.backend.shared.seed;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class DemoSeedRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoSeedRunner.class);

    private static final Set<String> ALLOWED_PROFILES = Set.of("local", "test");

    private final DemoSeedService demoSeedService;
    private final Environment environment;

    @Value("${smartschedule.seed.enabled:false}")
    private boolean seedEnabled;

    @Value("${smartschedule.seed.owner-email:}")
    private String ownerEmail;

    public DemoSeedRunner(DemoSeedService demoSeedService, Environment environment) {
        this.demoSeedService = demoSeedService;
        this.environment = environment;
    }

    @Override
    public void run(String... args) {
        // 1. Fail-closed: Seed is disabled by default
        if (!seedEnabled) {
            log.debug("Demo Seed is disabled (smartschedule.seed.enabled=false). Skipping.");
            return;
        }

        // 2. Fail-closed Environment Whitelist: ONLY "local" or "test" profiles are permitted
        String[] activeProfiles = environment.getActiveProfiles();
        if (activeProfiles.length == 0) {
            log.warn("SECURITY ALERT: Demo Seed requested but no active profile found. Aborting execution.");
            return;
        }

        boolean hasAllowedProfile = Arrays.stream(activeProfiles)
            .anyMatch(ALLOWED_PROFILES::contains);

        boolean hasBlockedProfile = Arrays.stream(activeProfiles)
            .anyMatch(p -> p.equalsIgnoreCase("prod") || p.equalsIgnoreCase("production") || p.equalsIgnoreCase("staging"));

        if (!hasAllowedProfile || hasBlockedProfile) {
            log.error("SECURITY ALERT: Demo Seed execution BLOCKED. Profiles: {}. Allowed: {}. Aborting.",
                Arrays.toString(activeProfiles), ALLOWED_PROFILES);
            return;
        }

        // 3. Fail-closed Owner Email: Must be explicitly provided
        if (ownerEmail == null || ownerEmail.trim().isEmpty()) {
            log.error("CONFIG ERROR: 'smartschedule.seed.owner-email' is required when smartschedule.seed.enabled=true.");
            return;
        }

        log.info("Demo Seed runner activated for owner '{}' under profiles {}", ownerEmail, Arrays.toString(activeProfiles));
        try {
            demoSeedService.seed(ownerEmail);
        } catch (Exception ex) {
            log.error("Failed to execute Demo Seed: {}", ex.getMessage(), ex);
            throw ex;
        }
    }
}
