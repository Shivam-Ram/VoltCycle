package com.voltcycle.web;

import com.voltcycle.model.*;
import com.voltcycle.repository.BatterySubmissionRepository;
import com.voltcycle.repository.CollectionCenterRepository;
import com.voltcycle.repository.EcoWalletRepository;
import com.voltcycle.repository.UserRepository;
import com.voltcycle.service.EcoRewardsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AdminControllerTest {
    private BatterySubmissionRepository submissions;
    private UserRepository users;
    private EcoWalletRepository wallets;
    private AdminController controller;

    @BeforeEach
    void setUp() {
        submissions = mock(BatterySubmissionRepository.class);
        users = mock(UserRepository.class);
        wallets = mock(EcoWalletRepository.class);
        controller = new AdminController(submissions, mock(CollectionCenterRepository.class), users,
            mock(PasswordEncoder.class), new EcoRewardsService(wallets));
    }

    @Test
    void approvalRecyclesSubmissionAndStoresReviewNote() {
        BatterySubmission submission = submission(SubmissionStatus.PENDING_VERIFICATION);
        submission.setConsumerPhone("+1 415-555-0123");
        when(submissions.findByIdForUpdate(7L)).thenReturn(Optional.of(submission));

        controller.verify(7L, new AdminController.VerifyRequest(true, "  Proof checked  "));

        assertEquals(SubmissionStatus.RECYCLED, submission.getStatus());
        assertEquals("Proof checked", submission.getReviewNote());
        assertNotNull(submission.getRecycledAt());
        verify(wallets).awardOneRecycledBattery("4155550123");
    }

    @Test
    void alreadyRecycledSubmissionCannotReceivePointsAgain() {
        when(submissions.findByIdForUpdate(7L)).thenReturn(Optional.of(submission(SubmissionStatus.RECYCLED)));

        assertThrows(IllegalStateException.class,
            () -> controller.verify(7L, new AdminController.VerifyRequest(true, null)));

        verifyNoInteractions(wallets);
    }

    @Test
    void submissionViewIncludesPhoneAndPointsEarned() {
        BatterySubmission submission = submission(SubmissionStatus.RECYCLED);
        submission.setConsumerPhone("+1 415-555-0123");

        var view = ApiViews.submission(submission);

        assertEquals("+1 415-555-0123", view.get("consumerPhone"));
        assertEquals(50, view.get("pointsEarned"));
    }

    @Test
    void rejectionReturnsPickupToCollectorAndClearsPreviousProof() {
        BatterySubmission submission = submission(SubmissionStatus.PENDING_VERIFICATION);
        User collector = new User();
        collector.setId(4L);
        collector.setName("Maya Patel");
        collector.setEmail("maya@voltcycle.local");
        submission.setAssignedCollector(collector);
        submission.setProofPhotoUrl("/uploads/old-proof.jpg");
        when(submissions.findByIdForUpdate(7L)).thenReturn(Optional.of(submission));

        controller.verify(7L, new AdminController.VerifyRequest(false, "Please retake the photo"));

        assertEquals(SubmissionStatus.REASSIGNED, submission.getStatus());
        assertEquals(collector, submission.getAssignedCollector());
        assertEquals("Please retake the photo", submission.getReviewNote());
        assertNull(submission.getProofPhotoUrl());
        assertNull(submission.getRecycledAt());
    }

    @Test
    void assigningCollectorKeepsConsumerSelectedCenter() {
        BatterySubmission submission = submission(SubmissionStatus.SUBMITTED);
        CollectionCenter center = new CollectionCenter();
        center.setId(3L);
        center.setCenterName("Kalyan Green Battery Hub");
        submission.setTargetCenter(center);
        User collector = new User();
        collector.setId(4L);
        collector.setName("Maya Patel");
        collector.setEmail("maya@voltcycle.local");
        collector.setRole(UserRole.ROLE_COLLECTOR);
        collector.setActive(true);
        when(submissions.findById(7L)).thenReturn(Optional.of(submission));
        when(users.findById(4L)).thenReturn(Optional.of(collector));

        controller.assign(7L, new AdminController.AssignRequest(4L));

        assertEquals(collector, submission.getAssignedCollector());
        assertEquals(SubmissionStatus.ASSIGNED, submission.getStatus());
        assertEquals(center, submission.getTargetCenter());
    }

    private BatterySubmission submission(SubmissionStatus status) {
        BatterySubmission submission = new BatterySubmission();
        submission.setId(7L);
        submission.setTrackingCode("BAT-123456");
        submission.setConsumerName("Ananya Rao");
        submission.setBatteryType(BatteryType.LI_ION);
        submission.setCondition(BatteryCondition.INTACT);
        submission.setQuantity(1);
        submission.setEstimatedWeightKg(0.45);
        submission.setHazardLevel(HazardLevel.LOW);
        submission.setSafeHandlingAdvice("Keep cool and dry.");
        submission.setDisposalMethod(DisposalMethod.PICKUP_SCHEDULED);
        submission.setStatus(status);
        return submission;
    }
}
