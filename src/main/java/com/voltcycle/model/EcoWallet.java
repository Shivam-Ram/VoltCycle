package com.voltcycle.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "eco_wallets")
@Getter
@Setter
@NoArgsConstructor
public class EcoWallet {
    @Id
    @Column(name = "phone", length = 20, nullable = false)
    private String phone;

    @Column(name = "total_points", nullable = false, columnDefinition = "INT DEFAULT 0")
    private int totalPoints;

    @Column(name = "batteries_recycled", nullable = false, columnDefinition = "INT DEFAULT 0")
    private int batteriesRecycled;

    @Column(name = "updated_at", nullable = false, columnDefinition = "TIMESTAMP")
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    void updateTimestamp() {
        updatedAt = LocalDateTime.now();
    }
}
