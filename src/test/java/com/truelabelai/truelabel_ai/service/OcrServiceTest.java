package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.client.GeminiApiClient;
import com.truelabelai.truelabel_ai.exception.InvalidImageException;
import com.truelabelai.truelabel_ai.service.impl.OcrServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OcrServiceTest {

    @Mock
    private GeminiApiClient geminiApiClient;

    private OcrServiceImpl ocrService;

    private static final byte[] VALID_JPEG = new byte[]{
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01
    };

    private static final byte[] VALID_PNG = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D
    };

    @BeforeEach
    void setUp() {
        ocrService = new OcrServiceImpl(geminiApiClient);
    }

    @Test
    @DisplayName("extractText with multiple photos forwards all images to Gemini Vision in one call")
    void testMultiPhotoExtraction() {
        MockMultipartFile front = new MockMultipartFile("images", "front.jpg", "image/jpeg", VALID_JPEG);
        MockMultipartFile back = new MockMultipartFile("images", "back.png", "image/png", VALID_PNG);

        when(geminiApiClient.generateContentWithVision(anyString(), anyList()))
                .thenReturn("{\"productName\":\"Almond Flour Cookies\"}");

        String result = ocrService.extractText(List.of(front, back));

        assertTrue(result.contains("Almond Flour Cookies"));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<GeminiApiClient.VisionImage>> captor = ArgumentCaptor.forClass(List.class);
        verify(geminiApiClient).generateContentWithVision(contains("2 photos of the SAME food product"), captor.capture());
        assertEquals(2, captor.getValue().size());
        assertEquals("image/jpeg", captor.getValue().get(0).mimeType());
        assertEquals("image/png", captor.getValue().get(1).mimeType());
    }

    @Test
    @DisplayName("extractText rejects more than 5 images")
    void testRejectsTooManyImages() {
        List<MultipartFile> sixImages = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            sixImages.add(new MockMultipartFile("images", "p" + i + ".jpg", "image/jpeg", VALID_JPEG));
        }

        assertThrows(InvalidImageException.class, () -> ocrService.extractText(sixImages));
        verifyNoInteractions(geminiApiClient);
    }
}
