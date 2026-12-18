package com.voltcycle.web;

import com.voltcycle.service.EcoRewardsService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rewards")
public class RewardsController {
    private final EcoRewardsService rewards;

    public RewardsController(EcoRewardsService rewards) {
        this.rewards = rewards;
    }

    @GetMapping("/{phone}")
    @Transactional(readOnly = true)
    public EcoRewardsService.WalletSummary getWallet(@PathVariable String phone) {
        return rewards.getWallet(phone);
    }
}
