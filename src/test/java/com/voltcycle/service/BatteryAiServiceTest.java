package com.voltcycle.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.voltcycle.model.BatteryCondition;
import com.voltcycle.model.BatteryType;
import com.voltcycle.model.HazardLevel;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BatteryAiServiceTest {
    private final BatteryAiService service = new BatteryAiService(new ObjectMapper());

    @Test
    void categorizesCommonDeviceHintsOffline() {
        Map<String, Object> result = service.categorize(null, null, "laptop", BatteryCondition.INTACT);

        assertEquals(BatteryType.LI_ION, result.get("batteryType"));
        assertEquals(BatteryCondition.INTACT, result.get("condition"));
        assertEquals(HazardLevel.LOW, result.get("hazardLevel"));
        assertTrue(((Number) result.get("estimatedWeightKg")).doubleValue() > 0);
        assertTrue(((String) result.get("estimatedRecoverySummary")).contains("Lithium"));
        assertTrue(((Map<?, ?>) result.get("estimatedRecovery")).containsKey("Lithium"));
    }

    @Test
    void flagsLeakingBatteryAsCriticalAndProvidesIsolationAdvice() {
        Map<String, Object> result = service.categorize(null, "old car battery", null, BatteryCondition.LEAKING);

        assertEquals(BatteryType.LEAD_ACID, result.get("batteryType"));
        assertEquals(HazardLevel.CRITICAL, result.get("hazardLevel"));
        assertTrue(((String) result.get("safeHandlingAdvice")).contains("non-flammable container"));
    }
}
