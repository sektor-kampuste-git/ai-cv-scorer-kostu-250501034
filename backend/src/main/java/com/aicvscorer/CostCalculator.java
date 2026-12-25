package com.aicvscorer;

import java.util.LinkedHashMap;
import java.util.Map;

final class CostCalculator {
    private CostCalculator() {
    }

    public static void main(String[] args) {
        try {
            Map<String, String> options = parse(args);
            long inputTokens = longValue(options, "input-tokens", 2_000);
            long outputTokens = longValue(options, "output-tokens", 600);
            long requestsPerUser = longValue(options, "requests-per-user", 5);
            long monthlyUsers = longValue(options, "users-per-month", 1_000);
            double cacheHitRate = doubleValue(options, "cache-hit-rate", 0.0);
            double inputRate = doubleValue(options, "input-rate",
                    envRate("LLM_INPUT_USD_PER_MILLION_TOKENS", 0.0));
            double outputRate = doubleValue(options, "output-rate",
                    envRate("LLM_OUTPUT_USD_PER_MILLION_TOKENS", 0.0));
            if (inputTokens < 0 || outputTokens < 0 || requestsPerUser < 0 || monthlyUsers < 0
                    || inputRate < 0 || outputRate < 0 || cacheHitRate < 0 || cacheHitRate > 1) {
                throw new IllegalArgumentException("Counts/rates must be non-negative and cache-hit-rate must be 0..1");
            }

            long monthlyRequests = Math.multiplyExact(requestsPerUser, monthlyUsers);
            double perRequest = (inputTokens * inputRate + outputTokens * outputRate) / 1_000_000.0;
            double monthlyCost = perRequest * monthlyRequests * (1.0 - cacheHitRate);
            Map<String, Object> report = new LinkedHashMap<>();
            report.put("assumptions", Map.of(
                    "inputTokensPerAnalysis", inputTokens,
                    "outputTokensPerAnalysis", outputTokens,
                    "inputUsdPerMillionTokens", inputRate,
                    "outputUsdPerMillionTokens", outputRate,
                    "requestsPerUserPerMonth", requestsPerUser,
                    "usersPerMonth", monthlyUsers,
                    "cacheHitRate", cacheHitRate));
            report.put("providerChargePerRequestUsd", round(perRequest, 8));
            report.put("totalRequestsPerMonth", monthlyRequests);
            report.put("estimatedProviderChargePerMonthUsd", round(monthlyCost, 4));
            report.put("note", "Provider-token charges only; excludes hosting, storage, bandwidth, electricity, and free-tier limits. Replace assumptions with measured token usage and current provider rates.");
            System.out.println(Json.stringify(report));
        } catch (Exception exception) {
            System.err.println("Cost calculation failed: " + exception.getMessage());
            System.err.println("Usage: --input-tokens N --output-tokens N --input-rate USD_PER_M --output-rate USD_PER_M --users-per-month N --requests-per-user N --cache-hit-rate 0..1");
            System.exit(2);
        }
    }

    private static Map<String, String> parse(String[] args) {
        Map<String, String> options = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            String key = args[i];
            if (!key.startsWith("--") || i + 1 >= args.length) {
                throw new IllegalArgumentException("Expected option/value pair near " + key);
            }
            String name = key.substring(2);
            if (!SetOfOptions.ALLOWED.contains(name)) {
                throw new IllegalArgumentException("Unknown option: " + key);
            }
            if (options.putIfAbsent(name, args[++i]) != null) {
                throw new IllegalArgumentException("Duplicate option: " + key);
            }
        }
        return options;
    }

    private static long longValue(Map<String, String> options, String key, long defaultValue) {
        String value = options.get(key);
        return value == null ? defaultValue : Long.parseLong(value);
    }

    private static double doubleValue(Map<String, String> options, String key, double defaultValue) {
        String value = options.get(key);
        return value == null ? defaultValue : Double.parseDouble(value);
    }

    private static double envRate(String name, double defaultValue) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : Double.parseDouble(value);
    }

    private static double round(double value, int digits) {
        double scale = Math.pow(10, digits);
        return Math.round(value * scale) / scale;
    }

    private static final class SetOfOptions {
        private static final java.util.Set<String> ALLOWED = java.util.Set.of(
                "input-tokens", "output-tokens", "requests-per-user", "users-per-month",
                "cache-hit-rate", "input-rate", "output-rate");
    }
}
