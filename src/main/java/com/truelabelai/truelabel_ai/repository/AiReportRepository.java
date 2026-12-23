package com.truelabelai.truelabel_ai.repository;

import com.truelabelai.truelabel_ai.entity.AiReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public interface AiReportRepository extends JpaRepository<AiReport, Long> {
    Optional<AiReport> findByProductId(Long productId);

    @Transactional
    void deleteByProductId(Long productId);
}
