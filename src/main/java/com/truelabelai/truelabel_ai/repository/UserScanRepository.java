package com.truelabelai.truelabel_ai.repository;

import com.truelabelai.truelabel_ai.entity.UserScan;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserScanRepository extends JpaRepository<UserScan, Long> {

    @EntityGraph(attributePaths = {"product"})
    Page<UserScan> findByUserId(Long userId, Pageable pageable);

    @EntityGraph(attributePaths = {"product"})
    java.util.List<UserScan> findByUserIdOrderByScannedAtDesc(Long userId);

    Optional<UserScan> findByIdAndUserId(Long id, Long userId);

    @Modifying
    @Query("DELETE FROM UserScan s WHERE s.user.id = :userId")
    void deleteByUserId(@Param("userId") Long userId);

    @Modifying
    @Query("DELETE FROM UserScan s WHERE s.product.id = :productId")
    void deleteByProductId(@Param("productId") Long productId);
}
