package com.voltcycle.web;

import com.voltcycle.model.BatterySubmission;
import com.voltcycle.model.SubmissionStatus;
import com.voltcycle.repository.BatterySubmissionRepository;
import com.voltcycle.repository.UserRepository;
import com.voltcycle.service.FileStorageService;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/collector")
public class CollectorController {
    private final BatterySubmissionRepository submissions;
    private final UserRepository users;
    private final FileStorageService storage;

    public CollectorController(BatterySubmissionRepository submissions, UserRepository users, FileStorageService storage) {
        this.submissions = submissions;
        this.users = users;
        this.storage = storage;
    }

    @GetMapping("/pickups")
    @Transactional(readOnly = true)
    Map<String, Object> pickups(org.springframework.security.core.Authentication authentication) {
        var collector = users.findByEmail(authentication.getName()).orElseThrow();
        List<BatterySubmission> assigned = submissions.findByAssignedCollectorOrderByCreatedAtDesc(collector);
        Comparator<BatterySubmission> hazardOrder = Comparator.comparingInt(s -> switch (s.getHazardLevel()) {
            case CRITICAL -> 0;
            case HIGH -> 1;
            case MEDIUM -> 2;
            case LOW -> 3;
        });
        return Map.of(
            "activePickups", assigned.stream()
                .filter(s -> s.getStatus() == SubmissionStatus.ASSIGNED || s.getStatus() == SubmissionStatus.REASSIGNED
                    || s.getStatus() == SubmissionStatus.PICKED_UP)
                .sorted(hazardOrder).map(ApiViews::submission).toList(),
            "history", assigned.stream()
                .filter(s -> s.getStatus() == SubmissionStatus.RECYCLED)
                .map(ApiViews::submission).toList(),
            "pendingVerification", assigned.stream()
                .filter(s -> s.getStatus() == SubmissionStatus.PENDING_VERIFICATION)
                .map(ApiViews::submission).toList()
        );
    }

    @PostMapping("/pickups/{id}/start")
    @Transactional
    Map<String, Object> start(@PathVariable Long id, org.springframework.security.core.Authentication authentication) {
        BatterySubmission submission = assignedSubmission(id, authentication.getName());
        if (submission.getStatus() != SubmissionStatus.ASSIGNED && submission.getStatus() != SubmissionStatus.REASSIGNED) {
            throw new IllegalStateException("Only assigned or reassigned pickups can be started");
        }
        submission.setStatus(SubmissionStatus.PICKED_UP);
        return ApiViews.submission(submission);
    }

    @PostMapping("/pickups/{id}/complete")
    @Transactional
    Map<String, Object> complete(@PathVariable Long id,
                                 org.springframework.security.core.Authentication authentication,
                                 @RequestParam MultipartFile proofPhoto) {
        BatterySubmission submission = assignedSubmission(id, authentication.getName());
        if (submission.getStatus() != SubmissionStatus.PICKED_UP) throw new IllegalStateException("Start the pickup before completing it");
        if (proofPhoto == null || proofPhoto.isEmpty()) throw new IllegalArgumentException("A proof photo is required to complete the pickup");
        if (!StringUtils.hasText(proofPhoto.getContentType()) || !proofPhoto.getContentType().startsWith("image/")) {
            throw new IllegalArgumentException("Proof photo must be an image");
        }
        submission.setProofPhotoUrl(storage.store(proofPhoto));
        submission.setStatus(SubmissionStatus.PENDING_VERIFICATION);
        return ApiViews.submission(submission);
    }

    private BatterySubmission assignedSubmission(Long id, String email) {
        BatterySubmission submission = submissions.findById(id).orElseThrow(() -> new IllegalArgumentException("Pickup not found"));
        if (submission.getAssignedCollector() == null || !submission.getAssignedCollector().getEmail().equals(email)) {
            throw new IllegalArgumentException("This pickup is not assigned to you");
        }
        return submission;
    }
}
