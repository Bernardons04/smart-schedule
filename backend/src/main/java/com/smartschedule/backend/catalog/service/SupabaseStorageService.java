package com.smartschedule.backend.catalog.service;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class SupabaseStorageService implements StorageService {

    private static final Logger log = LoggerFactory.getLogger(SupabaseStorageService.class);

    private final String supabaseUrl;
    private final String serviceRoleKey;
    private final HttpClient httpClient;

    public SupabaseStorageService(
            @Value("${supabase.url:https://example.supabase.co}") String supabaseUrl,
            @Value("${supabase.service-role-key:dummy-service-role-key}") String serviceRoleKey) {
        this.supabaseUrl = supabaseUrl.replaceAll("/+$", "");
        this.serviceRoleKey = serviceRoleKey;
        this.httpClient = HttpClient.newHttpClient();
    }

    @Override
    public String uploadFile(String bucket, String path, InputStream content, String contentType, long contentLength) {
        String normalizedPath = path.startsWith("/") ? path.substring(1) : path;
        String uploadEndpoint = String.format("%s/storage/v1/object/%s/%s", supabaseUrl, bucket, normalizedPath);

        try {
            byte[] bytes = content.readAllBytes();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(uploadEndpoint))
                    .header("Authorization", "Bearer " + serviceRoleKey)
                    .header("apikey", serviceRoleKey)
                    .header("Content-Type", contentType)
                    .header("x-upsert", "true")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(bytes))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Failed to upload file to Supabase Storage: status={} body={}",
                        response.statusCode(), response.body());
                throw new RuntimeException("Storage upload failed with HTTP status " + response.statusCode());
            }

            return String.format("%s/storage/v1/object/public/%s/%s", supabaseUrl, bucket, normalizedPath);
        } catch (Exception e) {
            log.error("Exception during upload to Supabase Storage: path={}", normalizedPath, e);
            throw new RuntimeException("Storage upload error: " + e.getMessage(), e);
        }
    }

    @Override
    public void deleteFileQuietly(String bucket, String path) {
        if (path == null || path.isBlank()) {
            return;
        }
        String normalizedPath = path.startsWith("/") ? path.substring(1) : path;
        String deleteEndpoint = String.format("%s/storage/v1/object/%s/%s", supabaseUrl, bucket, normalizedPath);

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(deleteEndpoint))
                    .header("Authorization", "Bearer " + serviceRoleKey)
                    .header("apikey", serviceRoleKey)
                    .DELETE()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("Storage deletion returned non-2xx status: bucket={} path={} status={} body={}",
                        bucket, normalizedPath, response.statusCode(), response.body());
            } else {
                log.info("Storage file successfully deleted: bucket={} path={}", bucket, normalizedPath);
            }
        } catch (Exception e) {
            log.warn("Failed to delete file from Supabase Storage: bucket={} path={} error={}",
                    bucket, normalizedPath, e.getMessage(), e);
        }
    }

    @Override
    public String extractPathFromUrl(String bucket, String publicUrl) {
        if (publicUrl == null || publicUrl.isBlank()) {
            return null;
        }
        String prefix = String.format("/storage/v1/object/public/%s/", bucket);
        int idx = publicUrl.indexOf(prefix);
        if (idx != -1) {
            return publicUrl.substring(idx + prefix.length());
        }
        return null;
    }
}
