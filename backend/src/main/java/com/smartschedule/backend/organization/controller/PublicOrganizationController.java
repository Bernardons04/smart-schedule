package com.smartschedule.backend.organization.controller;

import com.smartschedule.backend.organization.dto.PublicOrganizationResponse;
import com.smartschedule.backend.organization.service.PublicOrganizationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/organizations")
public class PublicOrganizationController {

    private final PublicOrganizationService publicOrganizationService;

    public PublicOrganizationController(PublicOrganizationService publicOrganizationService) {
        this.publicOrganizationService = publicOrganizationService;
    }

    @GetMapping("/{slug}")
    public ResponseEntity<PublicOrganizationResponse> getPublicOrganization(@PathVariable String slug) {
        PublicOrganizationResponse response = publicOrganizationService.getPublicOrganizationBySlug(slug);
        return ResponseEntity.ok(response);
    }
}
