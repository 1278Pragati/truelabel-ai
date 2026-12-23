package com.truelabelai.truelabel_ai.entity;

import com.truelabelai.truelabel_ai.enums.DietPreference;
import com.truelabelai.truelabel_ai.enums.HealthCondition;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "user_profiles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserProfile implements Persistable<Long> {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", insertable = false, updatable = false)
    private User user;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "allergens", columnDefinition = "jsonb")
    @Builder.Default
    private List<String> allergens = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(name = "diet_preference", nullable = false, length = 20)
    @Builder.Default
    private DietPreference dietPreference = DietPreference.NONE;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "conditions", columnDefinition = "jsonb")
    @Builder.Default
    private List<HealthCondition> conditions = new ArrayList<>();

    @Column(name = "max_sugar_g_per_100g")
    private Double maxSugarGPer100g;

    @Column(name = "max_sodium_mg_per_100g")
    private Double maxSodiumMgPer100g;

    @Column(name = "max_sat_fat_g_per_100g")
    private Double maxSatFatGPer100g;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Transient
    @Builder.Default
    private boolean isNew = true;

    @Override
    public Long getId() {
        return userId;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }
}
