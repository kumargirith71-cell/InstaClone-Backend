package com.example.Instagram.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.Transformation;
import com.cloudinary.utils.ObjectUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class CloudinaryService {

    public static final long MAX_AVATAR_BYTES = 5L * 1024 * 1024; // 5MB

    private final Cloudinary cloudinary;

    /**
     * Validates that an uploaded avatar is a non-empty image up to 5MB.
     */
    public static void validateAvatarFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new RuntimeException("Please select an image file");
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            throw new RuntimeException("Only image files are allowed for avatars");
        }
        if (file.getSize() > MAX_AVATAR_BYTES) {
            throw new RuntimeException("Avatar image must be 5MB or smaller");
        }
    }

    /**
     * Uploads an avatar image to Cloudinary with incoming resize/compression options.
     */
    public String uploadAvatar(MultipartFile file) {
        validateAvatarFile(file);

        Map<String, Object> uploadResult;
        try {
            // Cloudinary Java SDK Util.buildUploadParams only forwards "transformation" (not top-level width/height/crop/quality/fetch_format).
            Transformation<?> transformation = new Transformation<>()
                    .width(400)
                    .height(400)
                    .crop("limit")
                    .quality("auto:good")
                    .fetchFormat("auto");

            @SuppressWarnings("unchecked")
            Map<String, Object> result = (Map<String, Object>) cloudinary.uploader().upload(
                    file.getBytes(),
                    ObjectUtils.asMap(
                            "folder", "instagram_avatars",
                            "resource_type", "image",
                            "transformation", transformation
                    )
            );
            uploadResult = result;
        } catch (Exception e) {
            log.error("Cloudinary avatar upload failed: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to upload avatar", e);
        }

        Object secureUrl = uploadResult != null ? uploadResult.get("secure_url") : null;
        if (secureUrl == null || secureUrl.toString().isBlank()) {
            throw new RuntimeException("Failed to upload avatar");
        }
        return secureUrl.toString();
    }

    public String uploadFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return "/images/photo-1500530855697-b586d89ba3ee.jpg";
        }

        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> uploadResult = (Map<String, Object>) cloudinary.uploader().upload(
                    file.getBytes(),
                    ObjectUtils.asMap("resource_type", "auto")
            );
            return (String) uploadResult.get("secure_url");
        } catch (Exception e) {
            System.err.println("Cloudinary upload failed: " + e.getMessage() + ". Using fallback mock URL.");
            return "/images/photo-1500530855697-b586d89ba3ee.jpg";
        }
    }
}
