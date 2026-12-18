package com.voltcycle.service;

import com.voltcycle.model.SubmissionStatus;
import com.voltcycle.repository.BatterySubmissionRepository;
import com.voltcycle.repository.EcoWalletRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.Map;

@Component
public class EcoWalletBackfill {
    private static final Logger log = LoggerFactory.getLogger(EcoWalletBackfill.class);

    private final BatterySubmissionRepository submissions;
    private final EcoWalletRepository wallets;

    public EcoWalletBackfill(BatterySubmissionRepository submissions, EcoWalletRepository wallets) {
        this.submissions = submissions;
        this.wallets = wallets;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void syncRecycledSubmissions() {
        Map<String, Integer> recycledByPhone = new HashMap<>();
        for (String phone : submissions.findConsumerPhonesByStatus(SubmissionStatus.RECYCLED)) {
            String normalizedPhone = EcoRewardsService.normalizePhone(phone);
            if (StringUtils.hasText(normalizedPhone)) {
                recycledByPhone.merge(normalizedPhone, 1, Integer::sum);
            }
        }

        wallets.deleteAllInBatch();
        recycledByPhone.forEach((phone, count) -> wallets.reconcileWallet(phone, count * 50, count));
        int totalRecycled = recycledByPhone.values().stream().mapToInt(Integer::intValue).sum();
        log.info("Synchronized {} Eco-Wallets from {} recycled submissions", recycledByPhone.size(), totalRecycled);
    }
}
