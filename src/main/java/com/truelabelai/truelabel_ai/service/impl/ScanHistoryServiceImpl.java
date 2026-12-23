package com.truelabelai.truelabel_ai.service.impl;

import com.truelabelai.truelabel_ai.dto.response.PageResponse;
import com.truelabelai.truelabel_ai.dto.response.ScanResponse;
import com.truelabelai.truelabel_ai.entity.Product;
import com.truelabelai.truelabel_ai.entity.User;
import com.truelabelai.truelabel_ai.entity.UserScan;
import com.truelabelai.truelabel_ai.enums.InputType;
import com.truelabelai.truelabel_ai.exception.ResourceNotFoundException;
import com.truelabelai.truelabel_ai.repository.ProductRepository;
import com.truelabelai.truelabel_ai.repository.UserScanRepository;
import com.truelabelai.truelabel_ai.service.CurrentUserProvider;
import com.truelabelai.truelabel_ai.service.ScanHistoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScanHistoryServiceImpl implements ScanHistoryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final UserScanRepository userScanRepository;
    private final ProductRepository productRepository;
    private final CurrentUserProvider currentUserProvider;

    @Override
    @Transactional
    public void recordScan(Long productId, InputType source) {
        Optional<User> currentUserOpt = currentUserProvider.getOptionalCurrentUser();
        if (currentUserOpt.isEmpty()) {
            log.debug("Scan history not recorded: No authenticated user in context for product id {}", productId);
            return;
        }

        User user = currentUserOpt.get();
        Product product = productRepository.findById(productId).orElse(null);
        if (product == null) {
            log.warn("Cannot record scan: Product not found with id {}", productId);
            return;
        }

        UserScan scan = UserScan.builder()
                .user(user)
                .product(product)
                .source(source)
                .scannedAt(LocalDateTime.now())
                .build();

        userScanRepository.save(scan);
        log.info("Recorded scan for user id {} on product id {} via {}", user.getId(), productId, source);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ScanResponse> getCurrentUserScans(int page, int size) {
        User user = currentUserProvider.getCurrentUser();
        int cappedSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        int pageNumber = Math.max(0, page);

        Pageable pageable = PageRequest.of(pageNumber, cappedSize, Sort.by(Sort.Direction.DESC, "scannedAt"));
        Page<UserScan> scansPage = userScanRepository.findByUserId(user.getId(), pageable);

        List<ScanResponse> scanResponses = scansPage.getContent().stream()
                .map(this::mapToScanResponse)
                .toList();

        return new PageResponse<>(
                scanResponses,
                scansPage.getNumber(),
                scansPage.getSize(),
                scansPage.getTotalElements(),
                scansPage.getTotalPages()
        );
    }

    @Override
    @Transactional
    public void deleteScan(Long scanId) {
        User user = currentUserProvider.getCurrentUser();
        UserScan scan = userScanRepository.findByIdAndUserId(scanId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Scan not found with id: " + scanId));

        userScanRepository.delete(scan);
        log.info("Deleted scan id {} for user id {}", scanId, user.getId());
    }

    @Override
    @Transactional
    public void clearCurrentUserScans() {
        User user = currentUserProvider.getCurrentUser();
        userScanRepository.deleteByUserId(user.getId());
        log.info("Cleared scan history for user id {}", user.getId());
    }

    @Override
    @Transactional
    public void deleteByProductId(Long productId) {
        userScanRepository.deleteByProductId(productId);
        log.info("Deleted all scans for product id {}", productId);
    }

    private ScanResponse mapToScanResponse(UserScan scan) {
        Product product = scan.getProduct();
        return ScanResponse.builder()
                .scanId(scan.getId())
                .productId(product != null ? product.getId() : null)
                .productName(product != null ? product.getProductName() : null)
                .barcode(product != null ? product.getBarcode() : null)
                .source(scan.getSource())
                .scannedAt(scan.getScannedAt())
                .build();
    }
}
