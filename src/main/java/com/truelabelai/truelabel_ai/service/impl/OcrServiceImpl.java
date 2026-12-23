package com.truelabelai.truelabel_ai.service.impl;

import com.truelabelai.truelabel_ai.client.GeminiApiClient;
import com.truelabelai.truelabel_ai.client.GeminiApiClient.VisionImage;
import com.truelabelai.truelabel_ai.exception.InvalidImageException;
import com.truelabelai.truelabel_ai.service.OcrService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class OcrServiceImpl implements OcrService {

    private final GeminiApiClient geminiApiClient;

    private static final int MAX_IMAGES_PER_UPLOAD = 5;
    private static final long MAX_FILE_SIZE_BYTES = 10 * 1024 * 1024L; // 10MB
    private static final List<String> ALLOWED_CONTENT_TYPES = List.of(
            "image/jpeg", "image/png", "image/webp", "image/jpg"
    );

    @Override
    public String extractText(MultipartFile image) {
        validateImage(image);
        return extractText(List.of(image));
    }

    @Override
    public String extractText(List<MultipartFile> images) {
        if (images == null || images.isEmpty()) {
            throw new InvalidImageException("Uploaded file list is empty.");
        }
        if (images.size() > MAX_IMAGES_PER_UPLOAD) {
            throw new InvalidImageException("You can upload at most " + MAX_IMAGES_PER_UPLOAD + " photos at once.");
        }

        List<VisionImage> visionImages = new ArrayList<>();
        long totalBytes = 0;
        for (MultipartFile image : images) {
            validateImage(image);
            try {
                byte[] imageBytes = image.getBytes();
                totalBytes += imageBytes.length;
                String mimeType = image.getContentType() != null ? image.getContentType() : "image/jpeg";
                visionImages.add(new VisionImage(mimeType, imageBytes));
            } catch (IOException e) {
                throw new InvalidImageException("Failed to read image bytes: " + e.getMessage());
            }
        }

        String multiPhotoInstruction = visionImages.size() > 1
                ? "You are given " + visionImages.size() + " photos of the SAME food product (for example: front of pack, ingredients list, and nutrition facts table). Synthesize ALL visible text and details across ALL photos into ONE complete, unified JSON object. Use the front-of-pack photo for the full product name, brand, and marketing claims, and the back/side photos for the complete ordered ingredients list, mayContain allergen traces, and complete nutritional composition.\n"
                : "Read all visible text on this food label carefully.\n";

        String prompt = """
                You are an OCR and label extraction engine for food packages.
                """ + multiPhotoInstruction + """
                Extract the full product name (including brand and flavour if visible, or 'Unknown Product' if completely absent), optional short generic English product category (e.g. 'instant noodles', 'potato chips', 'breakfast cereal', 'cookies', or null if unclear), complete ordered ingredients list with percentages (if declared), front-of-pack nutritional/marketing claims with category (PROTEIN, SUGAR, FIBRE, FAT, GENERAL), complete nutritional composition with explicit 'basis' ('PER_100G' or 'PER_SERVING'; prefer the 'per 100g' column when both exist; servingSize must still be filled if printed), and any 'may contain / traces of / made in a facility that processes' allergen statements as a list of allergen names exactly as printed in 'mayContain' (or an empty array if none).
                IMPORTANT for compound/nested ingredients: When an ingredient contains nested sub-ingredients and sub-percentages in parentheses—for example 'Peanut Butter (62%) (Peanuts (98%), Stabilizer (INS 471), Salt)'—keep the sub-ingredients inside the parent's name or set 'percentage': null for nested sub-ingredients. ONLY assign a numeric 'percentage' to top-level ingredients so the sum of all numeric 'percentage' values never exceeds 100%.
                Do NOT invent or hallucinate missing values; return null for any field not visible in the photos.
                Return ONLY valid JSON matching this structure:
                {
                  "productName": "Extracted product title or 'Unknown Product'",
                  "category": "short generic English product type e.g. cookies",
                  "ingredients": [
                    {
                      "name": "Ingredient Name",
                      "quantity": "Quantity if visible or null",
                      "percentage": 10.5
                    }
                  ],
                  "claims": [
                    {
                      "text": "Claim text as printed",
                      "category": "PROTEIN"
                    }
                  ],
                  "mayContain": [
                    "peanuts",
                    "tree nuts"
                  ],
                  "composition": {
                    "basis": "PER_100G",
                    "servingSize": "30g",
                    "servingsPerPackage": 10.0,
                    "energyKcal": 150.0,
                    "proteinG": 5.0,
                    "carbohydratesG": 20.0,
                    "totalSugarG": 2.0,
                    "addedSugarG": 0.0,
                    "totalFatG": 5.0,
                    "saturatedFatG": 1.0,
                    "transFatG": 0.0,
                    "fibreG": 3.0,
                    "sodiumMg": 120.0,
                    "additionalNutrients": {
                      "Vitamin C": "10mg"
                    }
                  }
                }
                """;

        log.info("Initiating Gemini Vision OCR extraction for {} image(s), total size: {} bytes",
                visionImages.size(), totalBytes);

        String extractedJson;
        if (visionImages.size() == 1) {
            VisionImage single = visionImages.get(0);
            extractedJson = geminiApiClient.generateContentWithVision(prompt, single.mimeType(), single.bytes());
        } else {
            extractedJson = geminiApiClient.generateContentWithVision(prompt, visionImages);
        }

        log.info("Gemini Vision OCR extraction completed successfully.");
        return extractedJson;
    }

    private void validateImage(MultipartFile image) {
        if (image == null || image.isEmpty()) {
            throw new InvalidImageException("Uploaded file is empty.");
        }
        if (image.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new InvalidImageException("Image exceeds maximum allowed size of 10MB.");
        }
        String contentType = image.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase())) {
            throw new InvalidImageException("Only JPEG, PNG, and WebP images are supported.");
        }
        validateMagicBytes(image);
    }

    private void validateMagicBytes(MultipartFile image) {
        try {
            byte[] bytes = image.getBytes();
            if (bytes == null || bytes.length < 12) {
                throw new InvalidImageException("File is too small to be a valid image");
            }
            if (bytes[0] == 0x25 && bytes[1] == 0x50 && bytes[2] == 0x44 && bytes[3] == 0x46) {
                throw new InvalidImageException("Disguised PDF file detected; only JPEG, PNG, and WebP are allowed");
            }
            boolean isJpeg = (bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xD8 && bytes[2] == (byte) 0xFF);
            boolean isPng = (bytes[0] == (byte) 0x89 && bytes[1] == (byte) 0x50 && bytes[2] == (byte) 0x4E && bytes[3] == (byte) 0x47);
            boolean isWebP = (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                    && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P');

            if (!isJpeg && !isPng && !isWebP) {
                throw new InvalidImageException("Corrupted or unsupported image file header");
            }
        } catch (IOException e) {
            throw new InvalidImageException("Failed to read image bytes: " + e.getMessage());
        }
    }
}
