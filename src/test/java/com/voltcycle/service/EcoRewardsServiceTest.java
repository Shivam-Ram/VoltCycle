package com.voltcycle.service;

import com.voltcycle.model.EcoWallet;
import com.voltcycle.repository.EcoWalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class EcoRewardsServiceTest {
    private EcoWalletRepository wallets;
    private EcoRewardsService service;

    @BeforeEach
    void setUp() {
        wallets = mock(EcoWalletRepository.class);
        service = new EcoRewardsService(wallets);
    }

    @Test
    void awardingUsesAtomicIncrementWithNormalizedPhone() {
        service.awardRecycledBattery("+1 415-555-0123");

        verify(wallets).awardOneRecycledBattery("4155550123");
    }

    @Test
    void blankPhoneDoesNotCreateAWallet() {
        service.awardRecycledBattery(" -- ");

        verifyNoInteractions(wallets);
    }

    @Test
    void returnsMediumCouponForWalletAtOneHundredPoints() {
        EcoWallet wallet = new EcoWallet();
        wallet.setPhone("4155550123");
        wallet.setTotalPoints(100);
        wallet.setBatteriesRecycled(2);
        when(wallets.findById("4155550123")).thenReturn(Optional.of(wallet));

        EcoRewardsService.WalletSummary summary = service.getWallet("+1 415-555-0123");

        assertEquals("Medium", summary.level());
        assertEquals(10, summary.discountPercent());
        assertEquals(250, summary.nextTarget());
        assertEquals("VOLT10-0123", summary.couponCode());
    }

    @Test
    void highWalletGetsTwentyPercentCouponAndNoNextTarget() {
        EcoWallet wallet = new EcoWallet();
        wallet.setPhone("4155550123");
        wallet.setTotalPoints(250);
        wallet.setBatteriesRecycled(5);
        when(wallets.findById("4155550123")).thenReturn(Optional.of(wallet));

        EcoRewardsService.WalletSummary summary = service.getWallet("+1 415-555-0123");

        assertEquals("High", summary.level());
        assertEquals(20, summary.discountPercent());
        assertNull(summary.nextTarget());
        assertEquals("VOLT20-0123", summary.couponCode());
    }

    @Test
    void returnsStarterWalletWithoutPersistingUnknownPhone() {
        when(wallets.findById("9876500000")).thenReturn(Optional.empty());

        EcoRewardsService.WalletSummary summary = service.getWallet("98765-00000");

        assertEquals("Starter", summary.level());
        assertEquals(0, summary.totalPoints());
        assertEquals(0, summary.batteriesRecycled());
        assertEquals(100, summary.nextTarget());
        assertNull(summary.couponCode());
    }
}
