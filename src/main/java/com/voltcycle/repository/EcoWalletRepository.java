package com.voltcycle.repository;

import com.voltcycle.model.EcoWallet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EcoWalletRepository extends JpaRepository<EcoWallet, String> {
    @Modifying(flushAutomatically = true)
    @Query(value = """
        INSERT INTO eco_wallets (phone, total_points, batteries_recycled, updated_at)
        VALUES (:phone, 50, 1, CURRENT_TIMESTAMP)
        ON DUPLICATE KEY UPDATE
            total_points = total_points + 50,
            batteries_recycled = batteries_recycled + 1,
            updated_at = CURRENT_TIMESTAMP
        """, nativeQuery = true)
    void awardOneRecycledBattery(@Param("phone") String phone);

    @Modifying(flushAutomatically = true)
    @Query(value = """
        INSERT INTO eco_wallets (phone, total_points, batteries_recycled, updated_at)
        VALUES (:phone, :totalPoints, :batteriesRecycled, CURRENT_TIMESTAMP)
        ON DUPLICATE KEY UPDATE
            total_points = :totalPoints,
            batteries_recycled = :batteriesRecycled,
            updated_at = CURRENT_TIMESTAMP
        """, nativeQuery = true)
    void reconcileWallet(@Param("phone") String phone, @Param("totalPoints") int totalPoints,
                         @Param("batteriesRecycled") int batteriesRecycled);
}
