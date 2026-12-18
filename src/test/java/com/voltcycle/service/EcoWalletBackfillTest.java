package com.voltcycle.service;

import com.voltcycle.model.SubmissionStatus;
import com.voltcycle.repository.BatterySubmissionRepository;
import com.voltcycle.repository.EcoWalletRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EcoWalletBackfillTest {
    @Test
    void reconcilesExistingRecycledRowsIntoCanonicalPhoneWallets() {
        BatterySubmissionRepository submissions = mock(BatterySubmissionRepository.class);
        EcoWalletRepository wallets = mock(EcoWalletRepository.class);
        when(submissions.findConsumerPhonesByStatus(SubmissionStatus.RECYCLED))
            .thenReturn(List.of("+91 98765-43210", "9876543210", "98765 43210"));
        EcoWalletBackfill backfill = new EcoWalletBackfill(submissions, wallets);

        backfill.syncRecycledSubmissions();

        verify(wallets).deleteAllInBatch();
        verify(wallets).reconcileWallet("9876543210", 150, 3);
    }
}
