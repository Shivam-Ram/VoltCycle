package com.voltcycle.web;

import com.voltcycle.model.*;
import com.voltcycle.repository.BatterySubmissionRepository;
import com.voltcycle.repository.UserRepository;
import com.voltcycle.service.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CollectorControllerTest {
    private BatterySubmissionRepository submissions;
    private CollectorController controller;
    private User collector;

    @BeforeEach
    void setUp() {
        submissions = mock(BatterySubmissionRepository.class);
        controller = new CollectorController(submissions, mock(UserRepository.class), mock(FileStorageService.class));
        collector = new User();
        collector.setId(4L);
        collector.setName("Maya Patel");
        collector.setEmail("maya@voltcycle.local");
    }

    @Test
    void reassignedPickupCanBeRestarted() {
        assertCanStart(SubmissionStatus.REASSIGNED);
    }

    @Test
    void assignedPickupCanBeStarted() {
        assertCanStart(SubmissionStatus.ASSIGNED);
    }

    private void assertCanStart(SubmissionStatus initialStatus) {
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
        submission.setStatus(initialStatus);
        submission.setAssignedCollector(collector);
        when(submissions.findById(7L)).thenReturn(Optional.of(submission));

        controller.start(7L, new UsernamePasswordAuthenticationToken(collector.getEmail(), null));

        assertEquals(SubmissionStatus.PICKED_UP, submission.getStatus());
    }
}
