package com.voltcycle.repository;

import com.voltcycle.model.BatterySubmission;
import com.voltcycle.model.HazardLevel;
import com.voltcycle.model.SubmissionStatus;
import com.voltcycle.model.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BatterySubmissionRepository extends JpaRepository<BatterySubmission, Long> {
    Optional<BatterySubmission> findByTrackingCode(String trackingCode);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select submission from BatterySubmission submission where submission.id = :id")
    Optional<BatterySubmission> findByIdForUpdate(@Param("id") Long id);
    List<BatterySubmission> findAllByOrderByCreatedAtDesc();
    @Query("select submission.consumerPhone from BatterySubmission submission " +
        "where submission.status = :status and submission.consumerPhone is not null")
    List<String> findConsumerPhonesByStatus(@Param("status") SubmissionStatus status);
    List<BatterySubmission> findByAssignedCollectorOrderByCreatedAtDesc(User collector);
    List<BatterySubmission> findByAssignedCollectorAndStatusInOrderByCreatedAtDesc(User collector, List<SubmissionStatus> statuses);
    long countByStatusIn(List<SubmissionStatus> statuses);
    long countByHazardLevelAndStatusNot(HazardLevel hazardLevel, SubmissionStatus status);
}
