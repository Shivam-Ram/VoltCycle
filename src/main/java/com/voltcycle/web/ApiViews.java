package com.voltcycle.web;

import com.voltcycle.model.BatterySubmission;
import com.voltcycle.model.CollectionCenter;
import com.voltcycle.model.SubmissionStatus;
import com.voltcycle.model.User;

import java.util.Map;

final class ApiViews {
    private ApiViews() {}

    static Map<String, Object> center(CollectionCenter center) {
        return Map.ofEntries(
            Map.entry("id", center.getId()),
            Map.entry("centerName", center.getCenterName()),
            Map.entry("address", center.getAddress()),
            Map.entry("city", center.getCity()),
            Map.entry("acceptedTypes", center.getAcceptedTypes()),
            Map.entry("operatingHours", center.getOperatingHours() == null ? "" : center.getOperatingHours()),
            Map.entry("contactPhone", center.getContactPhone() == null ? "" : center.getContactPhone()),
            Map.entry("latitude", center.getLatitude() == null ? 0 : center.getLatitude()),
            Map.entry("longitude", center.getLongitude() == null ? 0 : center.getLongitude()),
            Map.entry("authorizedLicenseCode", center.getAuthorizedLicenseCode()));
    }

    static Map<String, Object> submission(BatterySubmission submission) {
        return Map.ofEntries(
            Map.entry("id", submission.getId()),
            Map.entry("trackingCode", submission.getTrackingCode()),
            Map.entry("consumerName", submission.getConsumerName()),
            Map.entry("consumerPhone", submission.getConsumerPhone() == null ? "" : submission.getConsumerPhone()),
            Map.entry("batteryType", submission.getBatteryType()),
            Map.entry("condition", submission.getCondition()),
            Map.entry("quantity", submission.getQuantity()),
            Map.entry("estimatedWeightKg", submission.getEstimatedWeightKg()),
            Map.entry("hazardLevel", submission.getHazardLevel()),
            Map.entry("safeHandlingAdvice", submission.getSafeHandlingAdvice()),
            Map.entry("estimatedRecoverySummary", submission.getEstimatedRecoverySummary() == null ? "" : submission.getEstimatedRecoverySummary()),
            Map.entry("reviewNote", submission.getReviewNote() == null ? "" : submission.getReviewNote()),
            Map.entry("disposalMethod", submission.getDisposalMethod()),
            Map.entry("pickupAddress", submission.getPickupAddress() == null ? "" : submission.getPickupAddress()),
            Map.entry("preferredDate", submission.getPreferredDate() == null ? "" : submission.getPreferredDate().toString()),
            Map.entry("status", submission.getStatus()),
            Map.entry("pointsEarned", submission.getStatus() == SubmissionStatus.RECYCLED ? 50 : 0),
            Map.entry("photoUrl", submission.getPhotoUrl() == null ? "" : submission.getPhotoUrl()),
            Map.entry("proofPhotoUrl", submission.getProofPhotoUrl() == null ? "" : submission.getProofPhotoUrl()),
            Map.entry("latitude", submission.getLatitude() == null ? 0 : submission.getLatitude()),
            Map.entry("longitude", submission.getLongitude() == null ? 0 : submission.getLongitude()),
            Map.entry("assignedCollector", submission.getAssignedCollector() == null ? "" : submission.getAssignedCollector().getName()),
            Map.entry("assignedCollectorId", submission.getAssignedCollector() == null ? 0L : submission.getAssignedCollector().getId()),
            Map.entry("targetCenter", submission.getTargetCenter() == null ? "" : submission.getTargetCenter().getCenterName()),
            Map.entry("targetCenterName", submission.getTargetCenter() == null ? "" : submission.getTargetCenter().getCenterName()),
            Map.entry("targetCenterId", submission.getTargetCenter() == null ? 0L : submission.getTargetCenter().getId()),
            Map.entry("createdAt", submission.getCreatedAt() == null ? "" : submission.getCreatedAt().toString()),
            Map.entry("updatedAt", submission.getUpdatedAt() == null ? "" : submission.getUpdatedAt().toString()),
            Map.entry("recycledAt", submission.getRecycledAt() == null ? "" : submission.getRecycledAt().toString()));
    }

    static Map<String, Object> collector(User user) {
        return Map.of("id", user.getId(), "name", user.getName(), "email", user.getEmail(), "active", user.isActive());
    }
}
