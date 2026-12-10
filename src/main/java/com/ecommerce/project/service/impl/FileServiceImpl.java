package com.ecommerce.project.service.impl;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.ecommerce.project.exception.APIException;
import com.ecommerce.project.service.FileService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Stores product images in Cloudinary. */
@Service
@RequiredArgsConstructor
public class FileServiceImpl implements FileService {
    private static final Logger logger = LoggerFactory.getLogger(FileServiceImpl.class);
    private static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/png", "image/webp", "image/gif");
    private static final long MAX_BYTES = 5L * 1024 * 1024;

    private final Cloudinary cloudinary;

    @Value("${cloudinary.folder:e-commerce/products}")
    private String folder;

    @Override
    public UploadedImage uploadImage(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new APIException("Choose an image to upload.");
        }
        if (file.getContentType() == null || !ALLOWED_TYPES.contains(file.getContentType().toLowerCase())) {
            throw new APIException("Only JPEG, PNG, WebP or GIF images are allowed.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new APIException("Images must be 5 MB or smaller.");
        }

        Map<?, ?> result;
        try {
            // resource_type "image" makes Cloudinary reject anything that isn't really an image,
            // whatever Content-Type the client claimed.
            result = cloudinary.uploader().upload(file.getBytes(), ObjectUtils.asMap(
                    "folder", folder,
                    "public_id", UUID.randomUUID().toString(),
                    "resource_type", "image",
                    "overwrite", false));
        } catch (RuntimeException e) {
            logger.warn("Cloudinary upload failed: {}", e.getMessage());
            throw new APIException("The image could not be uploaded. Please try another file.");
        }
        return new UploadedImage((String) result.get("secure_url"), (String) result.get("public_id"));
    }

    @Override
    public void deleteImage(String publicId) {
        if (publicId == null || publicId.isBlank()) {
            return;
        }
        try {
            cloudinary.uploader().destroy(publicId, ObjectUtils.asMap("resource_type", "image"));
        } catch (Exception e) {
            logger.warn("Could not delete Cloudinary image {}: {}", publicId, e.getMessage());
        }
    }
}
