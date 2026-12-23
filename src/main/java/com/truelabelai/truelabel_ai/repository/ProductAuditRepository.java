package com.truelabelai.truelabel_ai.repository;

import com.truelabelai.truelabel_ai.entity.ProductAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ProductAuditRepository extends JpaRepository<ProductAudit, Long> {

    @Modifying
    @Query("UPDATE ProductAudit p SET p.userId = NULL WHERE p.userId = :userId")
    void anonymizeUserId(@Param("userId") Long userId);
}
