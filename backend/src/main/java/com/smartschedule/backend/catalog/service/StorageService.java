package com.smartschedule.backend.catalog.service;

import java.io.InputStream;

public interface StorageService {

    /**
     * Uploads a file to the specified path in the given bucket.
     *
     * @param bucket bucket name (e.g., "service-images")
     * @param path target path within the bucket
     * @param content bytes stream
     * @param contentType MIME type of the file
     * @param contentLength size in bytes
     * @return public URL of the uploaded file
     */
    String uploadFile(String bucket, String path, InputStream content, String contentType, long contentLength);

    /**
     * Deletes a file from the given bucket, silently logging warnings on failure.
     *
     * @param bucket bucket name
     * @param path target path within the bucket
     */
    void deleteFileQuietly(String bucket, String path);

    /**
     * Extracts the relative path within the bucket from a given public URL.
     *
     * @param bucket bucket name
     * @param publicUrl full public URL
     * @return relative path inside the bucket, or null if cannot be parsed
     */
    String extractPathFromUrl(String bucket, String publicUrl);
}
