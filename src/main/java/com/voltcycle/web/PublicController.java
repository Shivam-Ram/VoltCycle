package com.voltcycle.web;

import com.voltcycle.model.*;
import com.voltcycle.repository.BatterySubmissionRepository;
import com.voltcycle.repository.CollectionCenterRepository;
import com.voltcycle.service.BatteryAiService;
import com.voltcycle.service.FileStorageService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

@RestController
@RequestMapping("/api/public")
public class PublicController {
    private final CollectionCenterRepository centers;
    private final BatterySubmissionRepository submissions;
    private final BatteryAiService ai;
    private final FileStorageService storage;

    public PublicController(CollectionCenterRepository centers, BatterySubmissionRepository submissions,
                            BatteryAiService ai, FileStorageService storage) {
        this.centers = centers;
        this.submissions = submissions;
        this.ai = ai;
        this.storage = storage;
    }

    @GetMapping("/centers")
    List<Map<String, Object>> centers(@RequestParam(required = false) String batteryType) {
        return centers.findAll().stream()
            .filter(center -> !StringUtils.hasText(batteryType) || center.getAcceptedTypes().contains(batteryType.toUpperCase(Locale.ROOT)))
            .map(ApiViews::center).toList();
    }

    @PostMapping("/categorize")
    Map<String, Object> categorize(@RequestParam(required = false) MultipartFile photo,
                                   @RequestParam(required = false) String description,
                                   @RequestParam(required = false) String deviceHint,
                                   @RequestParam(required = false, defaultValue = "INTACT") BatteryCondition condition) {
        return ai.categorize(photo, description, deviceHint, condition);
    }

    @PostMapping("/submissions")
    @Transactional
    ResponseEntity<Map<String, Object>> submit(
        @RequestParam String consumerName,
        @RequestParam(required = false) String consumerPhone,
        @RequestParam(defaultValue = "UNKNOWN") BatteryType batteryType,
        @RequestParam(defaultValue = "INTACT") BatteryCondition condition,
        @RequestParam(required = false) String quantity,
        @RequestParam(defaultValue = "DROP_OFF") DisposalMethod disposalMethod,
        @RequestParam(required = false) String pickupAddress,
        @RequestParam(required = false) String preferredDate,
        @RequestParam(required = false) String centerId,
        @RequestParam(required = false) String latitude,
        @RequestParam(required = false) String longitude,
        @RequestParam(required = false) String description,
        @RequestParam(required = false) String deviceHint,
        @RequestParam(required = false) MultipartFile photo) {
        if (!StringUtils.hasText(consumerName)) throw new IllegalArgumentException("Name is required");
        int normalizedQuantity = parseQuantity(quantity);
        if (disposalMethod == DisposalMethod.PICKUP_SCHEDULED && !StringUtils.hasText(pickupAddress)) {
            throw new IllegalArgumentException("Pickup address is required for a scheduled pickup");
        }
        Map<String, Object> assessment = ai.categorize(photo, description, deviceHint, condition);
        boolean visionAssessment = "GEMINI_VISION".equals(assessment.get("analysisMode"));
        BatteryType resolvedType = visionAssessment || batteryType == BatteryType.UNKNOWN
            ? (BatteryType) assessment.get("batteryType") : batteryType;
        BatteryCondition resolvedCondition = visionAssessment
            ? (BatteryCondition) assessment.get("condition") : condition;
        double unitWeight = visionAssessment
            ? ((Number) assessment.get("estimatedWeightKg")).doubleValue()
            : estimateWeight(resolvedType, 1);
        double weight = Math.round(unitWeight * normalizedQuantity * 100.0) / 100.0;
        Object rawRecovery = assessment.get("estimatedRecovery");
        if (!(rawRecovery instanceof Map<?, ?> recovery)) {
            throw new IllegalStateException("Battery assessment did not return material recovery estimates");
        }
        List<String> recoveryItems = new ArrayList<>();
        for (Map.Entry<?, ?> entry : recovery.entrySet()) {
            if (!(entry.getKey() instanceof String material) || !(entry.getValue() instanceof Number amount)) {
                throw new IllegalStateException("Battery assessment returned an invalid material recovery estimate");
            }
            recoveryItems.add(material + " " + String.format(Locale.ROOT, "%.3f kg", amount.doubleValue() * normalizedQuantity));
        }
        String recoverySummary = recoveryItems.stream()
            .reduce((first, second) -> first + " · " + second).orElse("Assessment pending");

        BatterySubmission submission = new BatterySubmission();
        submission.setTrackingCode(generateTrackingCode());
        submission.setConsumerName(consumerName.trim());
        submission.setConsumerPhone(consumerPhone);
        submission.setBatteryType(resolvedType);
        submission.setCondition(resolvedCondition);
        submission.setQuantity(normalizedQuantity);
        submission.setEstimatedWeightKg(weight);
        submission.setHazardLevel((HazardLevel) assessment.get("hazardLevel"));
        submission.setSafeHandlingAdvice((String) assessment.get("safeHandlingAdvice"));
        submission.setEstimatedRecoverySummary(recoverySummary);
        submission.setDisposalMethod(disposalMethod);
        submission.setPickupAddress(disposalMethod == DisposalMethod.PICKUP_SCHEDULED ? pickupAddress : null);
        submission.setPreferredDate(parseDate(preferredDate));
        submission.setPhotoUrl(storage.store(photo));
        submission.setStatus(SubmissionStatus.SUBMITTED);
        submission.setLatitude(parseCoordinate(latitude, -90, 90));
        submission.setLongitude(parseCoordinate(longitude, -180, 180));
        if (StringUtils.hasText(centerId)) {
            submission.setTargetCenter(centers.findById(Long.parseLong(centerId))
                .orElseThrow(() -> new IllegalArgumentException("Collection center not found")));
        } else {
            centers.findAll().stream()
                .filter(center -> center.getAcceptedTypes().contains(resolvedType.name()))
                .findFirst().ifPresent(submission::setTargetCenter);
        }
        submissions.save(submission);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiViews.submission(submission));
    }

    @GetMapping("/submissions/{trackingCode}")
    @Transactional(readOnly = true)
    ResponseEntity<Map<String, Object>> track(@PathVariable String trackingCode) {
        return submissions.findByTrackingCode(trackingCode.toUpperCase(Locale.ROOT))
            .map(ApiViews::submission)
            .map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private String generateTrackingCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            String code = "BAT-" + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
            if (submissions.findByTrackingCode(code).isEmpty()) return code;
        }
        throw new IllegalStateException("Could not generate a unique tracking code; try again");
    }

    private double estimateWeight(BatteryType type, int quantity) {
        double unit = switch (type) {
            case LI_ION -> 0.45;
            case LEAD_ACID -> 8.0;
            case NIMH -> 0.11;
            case ALKALINE -> 0.03;
            case BUTTON_CELL -> 0.01;
            case UNKNOWN -> 0.1;
        };
        return Math.round(unit * quantity * 100.0) / 100.0;
    }

    private int parseQuantity(String value) {
        if (!StringUtils.hasText(value)) return 1;
        try {
            int quantity = Integer.parseInt(value.trim());
            if (quantity < 1 || quantity > 500) throw new IllegalArgumentException("Quantity must be between 1 and 500");
            return quantity;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Quantity must be a whole number between 1 and 500");
        }
    }

    private LocalDate parseDate(String value) {
        if (!StringUtils.hasText(value)) return null;
        try {
            LocalDate date = LocalDate.parse(value);
            if (date.isBefore(LocalDate.now())) throw new IllegalArgumentException("Preferred date cannot be in the past");
            return date;
        } catch (java.time.format.DateTimeParseException exception) {
            throw new IllegalArgumentException("Preferred date must use YYYY-MM-DD format");
        }
    }

    private Double parseCoordinate(String value, double minimum, double maximum) {
        if (!StringUtils.hasText(value)) return null;
        try {
            double coordinate = Double.parseDouble(value);
            if (coordinate < minimum || coordinate > maximum) throw new IllegalArgumentException("Invalid location coordinate");
            return coordinate;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Invalid location coordinate");
        }
    }
}
