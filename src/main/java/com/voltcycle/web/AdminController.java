package com.voltcycle.web;

import com.voltcycle.model.*;
import com.voltcycle.repository.BatterySubmissionRepository;
import com.voltcycle.repository.CollectionCenterRepository;
import com.voltcycle.repository.UserRepository;
import com.voltcycle.service.EcoRewardsService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final BatterySubmissionRepository submissions;
    private final CollectionCenterRepository centers;
    private final UserRepository users;
    private final org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    private final EcoRewardsService rewards;

    public AdminController(BatterySubmissionRepository submissions, CollectionCenterRepository centers,
                          UserRepository users, org.springframework.security.crypto.password.PasswordEncoder passwordEncoder,
                          EcoRewardsService rewards) {
        this.submissions = submissions;
        this.centers = centers;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.rewards = rewards;
    }

    @GetMapping("/dashboard")
    @Transactional(readOnly = true)
    Map<String, Object> dashboard() {
        List<BatterySubmission> all = submissions.findAllByOrderByCreatedAtDesc();
        double recycledKg = all.stream().filter(s -> s.getStatus() == SubmissionStatus.RECYCLED)
            .mapToDouble(BatterySubmission::getEstimatedWeightKg).sum();
        Map<String, Long> categories = new LinkedHashMap<>();
        for (BatteryType type : BatteryType.values()) {
            long count = all.stream().filter(s -> s.getBatteryType() == type).count();
            if (count > 0) categories.put(type.name(), count);
        }
        Map<String, Double> materials = new LinkedHashMap<>();
        for (BatterySubmission submission : all) {
            if (submission.getStatus() != SubmissionStatus.RECYCLED) continue;
            double kg = submission.getEstimatedWeightKg();
            switch (submission.getBatteryType()) {
                case LI_ION -> {
                    add(materials, "Lithium", kg * .07);
                    add(materials, "Cobalt", kg * .12);
                    add(materials, "Nickel", kg * .15);
                }
                case LEAD_ACID -> add(materials, "Lead", kg * .65);
                case NIMH -> add(materials, "Nickel", kg * .30);
                case ALKALINE -> add(materials, "Zinc", kg * .20);
                case BUTTON_CELL, UNKNOWN -> {
                    add(materials, "Lithium", kg * .08);
                    add(materials, "Zinc", kg * .12);
                }
            }
        }
        long activePickups = all.stream().filter(s -> s.getStatus() == SubmissionStatus.ASSIGNED
            || s.getStatus() == SubmissionStatus.REASSIGNED
            || s.getStatus() == SubmissionStatus.PICKED_UP).count();
        long critical = all.stream().filter(s -> s.getHazardLevel() == HazardLevel.CRITICAL && s.getStatus() != SubmissionStatus.RECYCLED).count();
        return Map.of(
            "activePickups", activePickups,
            "criticalHazards", critical,
            "totalKgRecycled", Math.round(recycledKg * 100.0) / 100.0,
            "materialsRecoveredKg", materials,
            "categoryDistribution", categories,
            "centers", centers.findAll().stream().map(ApiViews::center).toList(),
            "submissions", all.stream().map(ApiViews::submission).toList(),
            "collectors", users.findByRoleAndActiveTrue(UserRole.ROLE_COLLECTOR).stream().map(ApiViews::collector).toList()
        );
    }

    @PostMapping("/submissions/{id}/assign")
    @Transactional
    Map<String, Object> assign(@PathVariable Long id, @RequestBody AssignRequest request) {
        BatterySubmission submission = findSubmission(id);
        if (submission.getStatus() != SubmissionStatus.SUBMITTED && submission.getStatus() != SubmissionStatus.ASSIGNED) {
            throw new IllegalStateException("Only submitted or assigned pickups can be routed");
        }
        if (request == null || request.collectorId() == null) throw new IllegalArgumentException("Collector id is required");
        User collector = users.findById(request.collectorId()).orElseThrow(() -> new IllegalArgumentException("Collector not found"));
        if (!collector.isActive() || collector.getRole() != UserRole.ROLE_COLLECTOR) throw new IllegalArgumentException("Select an active collector");
        submission.setAssignedCollector(collector);
        submission.setStatus(SubmissionStatus.ASSIGNED);
        return ApiViews.submission(submission);
    }

    @PostMapping("/submissions/{id}/verify")
    @Transactional
    Map<String, Object> verify(@PathVariable Long id, @RequestBody VerifyRequest request) {
        BatterySubmission submission = submissions.findByIdForUpdate(id)
            .orElseThrow(() -> new IllegalArgumentException("Submission not found"));
        if (submission.getStatus() != SubmissionStatus.PENDING_VERIFICATION) {
            throw new IllegalStateException("Only completed pickups pending verification can be approved");
        }
        if (request == null || request.approved() == null) {
            throw new IllegalArgumentException("Verification decision is required");
        }
        boolean awardPoints = request.approved() && submission.getStatus() != SubmissionStatus.RECYCLED;
        submission.setReviewNote(request.note() == null || request.note().isBlank() ? null : request.note().trim());
        if (request.approved()) {
            submission.setStatus(SubmissionStatus.RECYCLED);
            submission.setRecycledAt(LocalDateTime.now());
            if (awardPoints) rewards.awardRecycledBattery(submission.getConsumerPhone());
        } else {
            if (submission.getAssignedCollector() == null) {
                throw new IllegalStateException("Cannot return this submission to a collector because none is assigned");
            }
            submission.setStatus(SubmissionStatus.REASSIGNED);
            submission.setProofPhotoUrl(null);
            submission.setRecycledAt(null);
        }
        return ApiViews.submission(submission);
    }

    @DeleteMapping("/submissions/{id}")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteSubmission(@PathVariable Long id) {
        BatterySubmission submission = findSubmission(id);
        if (submission.getStatus() == SubmissionStatus.RECYCLED) throw new IllegalStateException("Recycled submissions cannot be deleted");
        submissions.delete(submission);
    }

    @PostMapping("/collectors")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Map<String, Object> createCollector(@Valid @RequestBody CollectorRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (users.findByEmail(email).isPresent()) throw new IllegalStateException("An account already uses this email");
        User collector = new User();
        collector.setName(request.name().trim());
        collector.setEmail(email);
        collector.setPassword(passwordEncoder.encode(request.password()));
        collector.setRole(UserRole.ROLE_COLLECTOR);
        collector.setActive(true);
        return ApiViews.collector(users.save(collector));
    }

    @DeleteMapping("/collectors/{id}")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteCollector(@PathVariable Long id) {
        User collector = users.findById(id).orElseThrow(() -> new IllegalArgumentException("Collector not found"));
        if (collector.getRole() != UserRole.ROLE_COLLECTOR) throw new IllegalArgumentException("Only collector accounts can be removed");
        List<BatterySubmission> assigned = submissions.findByAssignedCollectorOrderByCreatedAtDesc(collector);
        for (BatterySubmission submission : assigned) {
            submission.setAssignedCollector(null);
            if (submission.getStatus() == SubmissionStatus.ASSIGNED || submission.getStatus() == SubmissionStatus.REASSIGNED
                || submission.getStatus() == SubmissionStatus.PICKED_UP) {
                submission.setStatus(SubmissionStatus.SUBMITTED);
            }
        }
        users.delete(collector);
    }

    private BatterySubmission findSubmission(Long id) {
        return submissions.findById(id).orElseThrow(() -> new IllegalArgumentException("Submission not found"));
    }

    private void add(Map<String, Double> materials, String material, double amount) {
        materials.merge(material, amount, Double::sum);
    }

    record AssignRequest(Long collectorId) {}

    record VerifyRequest(Boolean approved, String note) {}

    record CollectorRequest(@NotBlank @Size(max = 100) String name,
                            @NotBlank @Email String email,
                            @NotBlank @Size(min = 8, max = 72) String password) {}
}
