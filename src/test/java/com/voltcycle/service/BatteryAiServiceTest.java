package com.voltcycle.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.voltcycle.model.BatteryCondition;
import com.voltcycle.model.BatteryType;
import com.voltcycle.model.HazardLevel;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class BatteryAiServiceTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final BatteryAiService service = new BatteryAiService(mapper);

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

    @Test
    void retriesRateLimitedModelsBeforeUsingRuleBasedFallback() throws Exception {
        RestClient.Builder clientBuilder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(clientBuilder).build();
        BatteryAiService geminiService = new BatteryAiService(mapper, clientBuilder.build());
        ReflectionTestUtils.setField(geminiService, "geminiApiKey", "test-key");

        expectStatus(server, "gemini-3.5-flash-lite", HttpStatus.TOO_MANY_REQUESTS);
        expectStatus(server, "gemini-2.5-flash", HttpStatus.SERVICE_UNAVAILABLE);
        server.expect(requestTo(geminiUrl("gemini-2.0-flash")))
            .andExpect(method(HttpMethod.POST))
            .andRespond(withStatus(HttpStatus.OK)
                .contentType(MediaType.APPLICATION_JSON)
                .body(successResponse()));

        Map<String, Object> result = geminiService.categorize(
            photo(), null, null, BatteryCondition.INTACT);

        server.verify();
        assertEquals(BatteryType.LI_ION, result.get("batteryType"));
        assertEquals("GEMINI_VISION", result.get("analysisMode"));
    }

    @Test
    void doesNotRetryNonAvailabilityErrors() {
        RestClient.Builder clientBuilder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(clientBuilder).build();
        BatteryAiService geminiService = new BatteryAiService(mapper, clientBuilder.build());
        ReflectionTestUtils.setField(geminiService, "geminiApiKey", "test-key");

        server.expect(requestTo(geminiUrl("gemini-3.5-flash-lite")))
            .andExpect(method(HttpMethod.POST))
            .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":\"invalid request\"}"));

        Map<String, Object> result = geminiService.categorize(
            photo(), null, "laptop", BatteryCondition.INTACT);

        server.verify();
        assertEquals(BatteryType.LI_ION, result.get("batteryType"));
        assertEquals("RULE_BASED", result.get("analysisMode"));
    }

    private void expectStatus(MockRestServiceServer server, String model, HttpStatus status) {
        server.expect(requestTo(geminiUrl(model)))
            .andExpect(method(HttpMethod.POST))
            .andRespond(withStatus(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":\"temporarily unavailable\"}"));
    }

    private String geminiUrl(String model) {
        return "https://generativelanguage.googleapis.com/v1beta/models/" + model
            + ":generateContent?key=test-key";
    }

    private MockMultipartFile photo() {
        return new MockMultipartFile("photo", "battery.jpg", "image/jpeg", new byte[]{1, 2, 3});
    }

    private String successResponse() throws Exception {
        Map<String, Object> assessment = Map.of(
            "batteryType", "LI_ION",
            "condition", "INTACT",
            "hazardLevel", "LOW",
            "safeHandlingAdvice", "Keep cool and dry.",
            "estimatedWeightKg", 0.4,
            "estimatedRecovery", Map.of(
                "Lithium", 0.01,
                "Cobalt", 0.02,
                "Lead", 0.0,
                "Zinc", 0.0,
                "Nickel", 0.03),
            "estimatedRecoverySummary", "Lithium 0.010 kg");
        String text = mapper.writeValueAsString(assessment);
        return mapper.writeValueAsString(Map.of(
            "candidates", List.of(Map.of(
                "content", Map.of("parts", List.of(Map.of("text", text)))))));
    }
}
