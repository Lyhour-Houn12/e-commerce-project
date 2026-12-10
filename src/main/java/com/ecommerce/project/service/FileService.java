package com.ecommerce.project.service;

import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

public interface FileService {

    /** Where an uploaded image ended up: the public HTTPS URL and the id needed to delete it later. */
    record UploadedImage(String url, String publicId) {
    }

    /** Validates that the file is an allowed image and uploads it. */
    UploadedImage uploadImage(MultipartFile file) throws IOException;

    /** Best-effort delete; failures are logged, not thrown. Does nothing for a null id. */
    void deleteImage(String publicId);
}
