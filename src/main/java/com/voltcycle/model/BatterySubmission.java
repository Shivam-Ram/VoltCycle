package com.voltcycle.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class BatterySubmission {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private String trackingCode;
    @Column(nullable = false)
    private String consumerName;
    private String consumerPhone;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BatteryType batteryType;
    @Enumerated(EnumType.STRING)
    @Column(name = "battery_condition", nullable = false)
    private BatteryCondition condition;
    @Column(nullable = false)
    private Integer quantity;
    @Column(nullable = false)
    private Double estimatedWeightKg;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private HazardLevel hazardLevel;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String safeHandlingAdvice;
    @Column(columnDefinition = "TEXT")
    private String estimatedRecoverySummary;
    @Column(columnDefinition = "TEXT")
    private String reviewNote;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DisposalMethod disposalMethod;
    @Column(length = 500)
    private String pickupAddress;
    private LocalDate preferredDate;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "VARCHAR(32)")
    private SubmissionStatus status;
    private String photoUrl;
    private String proofPhotoUrl;
    private Double latitude;
    private Double longitude;
    @ManyToOne(fetch = FetchType.LAZY)
    private User assignedCollector;
    @ManyToOne(fetch = FetchType.LAZY)
    private CollectionCenter targetCenter;
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @Column(nullable = false)
    private LocalDateTime updatedAt;
    private LocalDateTime recycledAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        if (status == null) status = SubmissionStatus.SUBMITTED;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
