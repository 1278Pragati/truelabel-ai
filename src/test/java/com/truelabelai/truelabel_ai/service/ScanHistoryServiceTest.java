package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.dto.response.PageResponse;
import com.truelabelai.truelabel_ai.dto.response.ScanResponse;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.entity.UserScan;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.enums.Role;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserScanRepository;
import com.truelabelai.truelabel_ai.service.impl.ScanHistoryServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ScanHistoryServiceTest {

    @Mock
    private UserScanRepository userScanRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CurrentUserProvider currentUserProvider;

    private ScanHistoryService scanHistoryService;

    private User testUser;
    private Product testProduct;

    @BeforeEach
    void setUp() {
        scanHistoryService = new ScanHistoryServiceImpl(userScanRepository, productRepository, currentUserProvider);

        testUser = User.builder()
                .id(1L)
                .email("user1@example.com")
                .role(Role.USER)
                .build();

        testProduct = Product.builder()
                .id(10L)
                .productName("Almond Milk")
                .barcode("123456789012")
                .inputType(InputType.IMAGE)
                .build();
    }

    @Test
    @DisplayName("recordScan: persists new UserScan when user and product exist")
    void testRecordScanSuccess() {
        when(currentUserProvider.getOptionalCurrentUser()).thenReturn(Optional.of(testUser));
        when(productRepository.findById(10L)).thenReturn(Optional.of(testProduct));

        scanHistoryService.recordScan(10L, InputType.IMAGE);

        ArgumentCaptor<UserScan> captor = ArgumentCaptor.forClass(UserScan.class);
        verify(userScanRepository, times(1)).save(captor.capture());

        UserScan saved = captor.getValue();
        assertEquals(testUser, saved.getUser());
        assertEquals(testProduct, saved.getProduct());
        assertEquals(InputType.IMAGE, saved.getSource());
        assertNotNull(saved.getScannedAt());
    }

    @Test
    @DisplayName("recordScan: does not persist if user is not present in SecurityContext")
    void testRecordScanNoUserNoOp() {
        when(currentUserProvider.getOptionalCurrentUser()).thenReturn(Optional.empty());

        scanHistoryService.recordScan(10L, InputType.BARCODE);

        verify(userScanRepository, never()).save(any());
    }

    @Test
    @DisplayName("getCurrentUserScans: returns paginated scans ordered by scannedAt descending")
    void testGetCurrentUserScans() {
        when(currentUserProvider.getCurrentUser()).thenReturn(testUser);

        UserScan scan1 = UserScan.builder()
                .id(101L)
                .user(testUser)
                .product(testProduct)
                .source(InputType.IMAGE)
                .scannedAt(LocalDateTime.now().minusMinutes(5))
                .build();

        Page<UserScan> scanPage = new PageImpl<>(List.of(scan1));
        when(userScanRepository.findByUserId(eq(1L), any(Pageable.class))).thenReturn(scanPage);

        PageResponse<ScanResponse> response = scanHistoryService.getCurrentUserScans(0, 20);

        assertNotNull(response);
        assertEquals(1, response.content().size());
        ScanResponse item = response.content().get(0);
        assertEquals(101L, item.getScanId());
        assertEquals(10L, item.getProductId());
        assertEquals("Almond Milk", item.getProductName());
        assertEquals("123456789012", item.getBarcode());
        assertEquals(InputType.IMAGE, item.getSource());
    }

    @Test
    @DisplayName("deleteScan: deletes scan when owned by the current user")
    void testDeleteOwnScanSuccess() {
        when(currentUserProvider.getCurrentUser()).thenReturn(testUser);

        UserScan scan = UserScan.builder()
                .id(101L)
                .user(testUser)
                .product(testProduct)
                .build();

        when(userScanRepository.findByIdAndUserId(101L, 1L)).thenReturn(Optional.of(scan));

        scanHistoryService.deleteScan(101L);

        verify(userScanRepository, times(1)).delete(scan);
    }

    @Test
    @DisplayName("deleteScan: throws 404 ResourceNotFoundException when scan belongs to another user or does not exist")
    void testDeleteScanNotFoundOrOtherUserThrows404() {
        when(currentUserProvider.getCurrentUser()).thenReturn(testUser);
        when(userScanRepository.findByIdAndUserId(999L, 1L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> scanHistoryService.deleteScan(999L));
        verify(userScanRepository, never()).delete(any());
    }

    @Test
    @DisplayName("clearCurrentUserScans: deletes all scans for current user")
    void testClearCurrentUserScans() {
        when(currentUserProvider.getCurrentUser()).thenReturn(testUser);

        scanHistoryService.clearCurrentUserScans();

        verify(userScanRepository, times(1)).deleteByUserId(1L);
    }

    @Test
    @DisplayName("deleteByProductId: deletes all scans for product")
    void testDeleteByProductId() {
        scanHistoryService.deleteByProductId(10L);

        verify(userScanRepository, times(1)).deleteByProductId(10L);
    }
}
