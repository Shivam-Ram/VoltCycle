package com.voltcycle.service;

import com.voltcycle.model.EcoWallet;
import com.voltcycle.repository.EcoWalletRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class EcoRewardsService {
    private final EcoWalletRepository wallets;

    public EcoRewardsService(EcoWalletRepository wallets) {
        this.wallets = wallets;
    }

    @Transactional
    public void awardRecycledBattery(String phone) {
        String normalizedPhone = normalizePhone(phone);
        if (!StringUtils.hasText(normalizedPhone)) return;
        wallets.awardOneRecycledBattery(normalizedPhone);
    }

    @Transactional(readOnly = true)
    public WalletSummary getWallet(String phone) {
        String normalizedPhone = normalizePhone(phone);
        EcoWallet wallet = StringUtils.hasText(normalizedPhone)
            ? wallets.findById(normalizedPhone).orElseGet(() -> emptyWallet(normalizedPhone))
            : emptyWallet("");

        int points = wallet.getTotalPoints();
        String suffix = lastFourDigits(normalizedPhone);
        if (points >= 250) {
            return new WalletSummary(normalizedPhone, points, wallet.getBatteriesRecycled(),
                "High", 20, null, "VOLT20-" + suffix);
        }
        if (points >= 100) {
            return new WalletSummary(normalizedPhone, points, wallet.getBatteriesRecycled(),
                "Medium", 10, 250, "VOLT10-" + suffix);
        }
        return new WalletSummary(normalizedPhone, points, wallet.getBatteriesRecycled(),
            "Starter", 0, 100, null);
    }

    public static String normalizePhone(String phone) {
        if (phone == null) return "";
        String digits = phone.replaceAll("\\D", "");
        return digits.length() > 10 ? digits.substring(digits.length() - 10) : digits;
    }

    private String lastFourDigits(String phone) {
        String digits = phone.replaceAll("\\D", "");
        return digits.substring(Math.max(0, digits.length() - 4));
    }

    private EcoWallet emptyWallet(String phone) {
        EcoWallet wallet = new EcoWallet();
        wallet.setPhone(phone);
        return wallet;
    }

    public record WalletSummary(String phone, int totalPoints, int batteriesRecycled, String level,
                                int discountPercent, Integer nextTarget, String couponCode) {
    }
}
