package com.voltcycle.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.voltcycle.model.BatteryCondition;
import com.voltcycle.model.BatteryType;
import com.voltcycle.model.HazardLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class BatteryAiService {
    private static final Logger log = LoggerFactory.getLogger(BatteryAiService.class);
    private static final String HIGH_RISK_ADVICE = "DO NOT crush or puncture; isolate in a non-flammable container away from heat. Avoid direct contact and contact the collection team for safe handling.";
    private static final String SAFE_ADVICE = "Tape exposed terminals, keep batteries cool and dry, and take them to an authorized collection facility. Never place batteries in household waste.";
    private static final String GEMINI_URL_PREFIX = "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final String PRIMARY_MODEL = "gemini-3.5-flash-lite";
    private static final List<String> FALLBACK_MODELS = List.of("gemini-2.5-flash", "gemini-2.0-flash");
    private static final long RETRY_DELAY_MILLIS = 800;

    private final ObjectMapper mapper;
    private final RestClient restClient;

    @Value("${GEMINI_API_KEY:}")
    private String geminiApiKey;

    @Autowired
    public BatteryAiService(ObjectMapper mapper) {
        this(mapper, RestClient.create());
    }

    BatteryAiService(ObjectMapper mapper, RestClient restClient) {
        this.mapper = mapper;
        this.restClient = restClient;
    }

    public Map<String, Object> categorize(MultipartFile photo, String description, String deviceHint,
                                          BatteryCondition condition) {
        if (!StringUtils.hasText(geminiApiKey)) {
            log.info("Battery categorization mode: rule-based fallback (GEMINI_API_KEY is not configured)");
            return ruleBased(description, deviceHint, condition);
        }

        try {
            if (photo == null || photo.isEmpty()) {
                throw new IllegalArgumentException("Gemini Vision requires an uploaded battery photo");
            }
            GeminiCategorization result = geminiCategorize(photo);
            log.info("Battery categorization mode: Gemini Vision model={} batteryType={}",
                result.model(), result.result().get("batteryType"));
            return result.result();
        } catch (Exception exception) {
            if (exception instanceof InterruptedException) Thread.currentThread().interrupt();
            log.warn("Battery categorization mode: rule-based fallback (Gemini Vision failed: {})",
                exception.getClass().getSimpleName());
            return ruleBased(description, deviceHint, condition);
        }
    }

    private GeminiCategorization geminiCategorize(MultipartFile photo) throws IOException, InterruptedException {
        String mimeType = photo.getContentType();
        if (!StringUtils.hasText(mimeType) || !mimeType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            throw new IllegalArgumentException("Uploaded battery photo must be an image");
        }

        String prompt = """
            Analyze only the attached photo. Identify the visible battery chemistry and visible physical condition.
            Do not use or assume device, user, or text descriptions. If the battery or damage cannot be identified
            from the image, return UNKNOWN and INTACT only when its condition is visibly intact; otherwise return DAMAGED.
            Return JSON only with these fields:
            batteryType: one of LI_ION, ALKALINE, LEAD_ACID, NIMH, BUTTON_CELL, UNKNOWN
            condition: one of INTACT, SWOLLEN, LEAKING, DAMAGED
            hazardLevel: one of LOW, MEDIUM, HIGH, CRITICAL
            safeHandlingAdvice: short safety instruction appropriate to the visible condition
            estimatedWeightKg: estimated weight of one pictured battery, as a number
            estimatedRecovery: an object with numeric kilograms per pictured battery for Lithium, Cobalt, Lead, Zinc, Nickel
            estimatedRecoverySummary: concise, labeled material estimates in kilograms for one pictured battery
            """;

        List<Map<String, Object>> parts = new ArrayList<>();
        parts.add(Map.of("text", prompt));
        parts.add(Map.of("inline_data", Map.of(
            "mime_type", mimeType,
            "data", Base64.getEncoder().encodeToString(photo.getBytes()))));
        Map<String, Object> request = Map.of(
            "contents", List.of(Map.of("parts", parts)),
            "generationConfig", Map.of("responseMimeType", "application/json", "temperature", 0.1));

        GeminiResponse response = generateContentWithFallback(request);
        JsonNode answer = readAnswer(response.body());

        BatteryType type = requiredEnum(BatteryType.class, answer.path("batteryType").asText());
        BatteryCondition condition = requiredEnum(BatteryCondition.class, answer.path("condition").asText());
        HazardLevel hazard = requiredEnum(HazardLevel.class, answer.path("hazardLevel").asText());
        hazard = saferHazard(hazard, condition);
        Map<String, Double> recovery = readRecovery(answer.path("estimatedRecovery"));
        double weight = answer.path("estimatedWeightKg").asDouble(-1);
        if (!Double.isFinite(weight) || weight < 0 || weight > 500) {
            throw new IllegalArgumentException("Gemini returned an invalid estimated battery weight");
        }

        String advice = hazard == HazardLevel.HIGH || hazard == HazardLevel.CRITICAL
            ? HIGH_RISK_ADVICE
            : nonEmpty(answer.path("safeHandlingAdvice").asText(), SAFE_ADVICE);
        String recoverySummary = nonEmpty(answer.path("estimatedRecoverySummary").asText(), recoverySummary(recovery, 1));
        List<String> recommendedTypes = type == BatteryType.UNKNOWN
            ? List.of("LI_ION", "LEAD_ACID", "NIMH", "ALKALINE", "BUTTON_CELL")
            : List.of(type.name());

        Map<String, Object> result = Map.ofEntries(
            Map.entry("batteryType", type),
            Map.entry("condition", condition),
            Map.entry("hazardLevel", hazard),
            Map.entry("safeHandlingAdvice", advice),
            Map.entry("estimatedWeightKg", weight),
            Map.entry("estimatedRecovery", recovery),
            Map.entry("estimatedRecoverySummary", recoverySummary),
            Map.entry("recommendedCenterTypes", recommendedTypes),
            Map.entry("analysisMode", "GEMINI_VISION"));
        return new GeminiCategorization(response.model(), result);
    }

    private GeminiResponse generateContentWithFallback(Map<String, Object> request) throws InterruptedException {
        try {
            return new GeminiResponse(PRIMARY_MODEL, generateContent(request, PRIMARY_MODEL));
        } catch (RestClientResponseException exception) {
            if (!isRetryable(exception)) throw exception;

            RestClientResponseException lastFailure = exception;
            String failedModel = PRIMARY_MODEL;
            for (String fallbackModel : FALLBACK_MODELS) {
                log.warn("Gemini Vision model={} returned status {}; retrying with model={}",
                    failedModel, lastFailure.getStatusCode().value(), fallbackModel);
                Thread.sleep(RETRY_DELAY_MILLIS);
                try {
                    return new GeminiResponse(fallbackModel, generateContent(request, fallbackModel));
                } catch (RestClientResponseException fallbackException) {
                    if (!isRetryable(fallbackException)) throw fallbackException;
                    lastFailure = fallbackException;
                    failedModel = fallbackModel;
                }
            }
            throw lastFailure;
        }
    }

    private String generateContent(Map<String, Object> request, String model) {
        String urlTemplate = geminiUrlTemplate(model);
        try {
            return restClient.post()
                .uri(urlTemplate, geminiApiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(String.class);
        } catch (RestClientResponseException exception) {
            String responseBody = exception.getResponseBodyAsString();
            if (StringUtils.hasText(geminiApiKey)) responseBody = responseBody.replace(geminiApiKey, "[REDACTED]");
            log.error("Gemini Vision returned a non-success response: url={} status={} responseBody={}",
                urlTemplate.replace("{key}", "[REDACTED]"),
                exception.getStatusCode().value(),
                responseBody);
            throw exception;
        }
    }

    private String geminiUrlTemplate(String model) {
        return GEMINI_URL_PREFIX + model + ":generateContent?key={key}";
    }

    private boolean isRetryable(RestClientResponseException exception) {
        int status = exception.getStatusCode().value();
        return status == 429 || status == 503;
    }

    private record GeminiResponse(String model, String body) {}

    private record GeminiCategorization(String model, Map<String, Object> result) {}

    private JsonNode readAnswer(String response) throws IOException {
        if (!StringUtils.hasText(response)) throw new IllegalArgumentException("Gemini returned an empty response");
        JsonNode root = mapper.readTree(response);
        for (JsonNode part : root.path("candidates").path(0).path("content").path("parts")) {
            String text = part.path("text").asText();
            int start = text.indexOf('{');
            int end = text.lastIndexOf('}');
            if (start >= 0 && end > start) return mapper.readTree(text.substring(start, end + 1));
        }
        throw new IllegalArgumentException("Gemini response did not contain a battery assessment");
    }

    private Map<String, Double> readRecovery(JsonNode source) {
        if (!source.isObject()) throw new IllegalArgumentException("Gemini response did not include recovery estimates");
        Map<String, Double> recovery = new LinkedHashMap<>();
        for (String material : List.of("Lithium", "Cobalt", "Lead", "Zinc", "Nickel")) {
            JsonNode amount = source.get(material);
            if (amount == null || !amount.isNumber() || !Double.isFinite(amount.asDouble()) || amount.asDouble() < 0) {
                throw new IllegalArgumentException("Gemini returned an invalid " + material + " estimate");
            }
            recovery.put(material, amount.asDouble());
        }
        return recovery;
    }

    private Map<String, Object> ruleBased(String description, String deviceHint, BatteryCondition requestedCondition) {
        String clue = ((description == null ? "" : description) + " " + (deviceHint == null ? "" : deviceHint))
            .toLowerCase(Locale.ROOT);
        BatteryType type = BatteryType.UNKNOWN;
        if (containsAny(clue, "laptop", "phone", "ev", "electric vehicle", "power bank", "lithium", "drone")) type = BatteryType.LI_ION;
        else if (containsAny(clue, "car", "automotive", "lead acid", "lead-acid")) type = BatteryType.LEAD_ACID;
        else if (containsAny(clue, "nimh", "hybrid", "rechargeable aa")) type = BatteryType.NIMH;
        else if (containsAny(clue, "button", "coin cell", "watch")) type = BatteryType.BUTTON_CELL;
        else if (containsAny(clue, "alkaline", " aa", "aaa", "remote", "torch")) type = BatteryType.ALKALINE;

        BatteryCondition condition = requestedCondition == null ? BatteryCondition.INTACT : requestedCondition;
        HazardLevel hazard = switch (condition) {
            case LEAKING -> HazardLevel.CRITICAL;
            case SWOLLEN -> HazardLevel.HIGH;
            case DAMAGED -> HazardLevel.MEDIUM;
            case INTACT -> type == BatteryType.UNKNOWN ? HazardLevel.MEDIUM : HazardLevel.LOW;
        };
        Map<String, Double> recovery = recoveryPerUnit(type);
        List<String> recommendedTypes = type == BatteryType.UNKNOWN
            ? List.of("LI_ION", "LEAD_ACID", "NIMH", "ALKALINE", "BUTTON_CELL")
            : List.of(type.name());

        return Map.ofEntries(
            Map.entry("batteryType", type),
            Map.entry("condition", condition),
            Map.entry("hazardLevel", hazard),
            Map.entry("safeHandlingAdvice", hazard == HazardLevel.HIGH || hazard == HazardLevel.CRITICAL ? HIGH_RISK_ADVICE : SAFE_ADVICE),
            Map.entry("estimatedWeightKg", estimatedWeight(type)),
            Map.entry("estimatedRecovery", recovery),
            Map.entry("estimatedRecoverySummary", recoverySummary(recovery, 1)),
            Map.entry("recommendedCenterTypes", recommendedTypes),
            Map.entry("analysisMode", "RULE_BASED"));
    }

    private Map<String, Double> recoveryPerUnit(BatteryType type) {
        return switch (type) {
            case LI_ION -> Map.of("Lithium", 0.008, "Cobalt", 0.012, "Lead", 0.0, "Zinc", 0.0, "Nickel", 0.015);
            case LEAD_ACID -> Map.of("Lithium", 0.0, "Cobalt", 0.0, "Lead", 2.4, "Zinc", 0.0, "Nickel", 0.0);
            case NIMH -> Map.of("Lithium", 0.0, "Cobalt", 0.0, "Lead", 0.0, "Zinc", 0.0, "Nickel", 0.025);
            case ALKALINE -> Map.of("Lithium", 0.0, "Cobalt", 0.0, "Lead", 0.0, "Zinc", 0.008, "Nickel", 0.0);
            case BUTTON_CELL, UNKNOWN -> Map.of("Lithium", 0.002, "Cobalt", 0.001, "Lead", 0.0, "Zinc", 0.001, "Nickel", 0.001);
        };
    }

    private String recoverySummary(Map<String, Double> recovery, int quantity) {
        return recovery.entrySet().stream()
            .filter(entry -> entry.getValue() > 0)
            .map(entry -> entry.getKey() + " " + String.format(Locale.ROOT, "%.3f kg", entry.getValue() * quantity))
            .reduce((first, second) -> first + " · " + second)
            .orElse("No recoverable material estimate available");
    }

    private double estimatedWeight(BatteryType type) {
        return switch (type) {
            case LI_ION -> 0.45;
            case LEAD_ACID -> 8.0;
            case NIMH -> 0.11;
            case ALKALINE -> 0.03;
            case BUTTON_CELL -> 0.01;
            case UNKNOWN -> 0.1;
        };
    }

    private HazardLevel saferHazard(HazardLevel hazard, BatteryCondition condition) {
        if (condition == BatteryCondition.LEAKING && hazard.ordinal() < HazardLevel.CRITICAL.ordinal()) return HazardLevel.CRITICAL;
        if (condition == BatteryCondition.SWOLLEN && hazard.ordinal() < HazardLevel.HIGH.ordinal()) return HazardLevel.HIGH;
        return hazard;
    }

    private boolean containsAny(String text, String... clues) {
        for (String clue : clues) if (text.contains(clue)) return true;
        return false;
    }

    private String nonEmpty(String value, String fallback) {
        return StringUtils.hasText(value) ? value : fallback;
    }

    private <T extends Enum<T>> T requiredEnum(Class<T> type, String value) {
        try {
            return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Gemini returned an invalid " + type.getSimpleName() + ": " + value, exception);
        }
    }
}
