package com.sellside.algo.bdt;

import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses YAML scenario files into BdtScenario objects. Handles time parsing
 * from relative format (e.g., "T+1:42:30.004") into absolute nanoseconds.
 */
public class ScenarioParser {

    private static final Pattern TIME_PATTERN = Pattern.compile(
            "T\\+(?:(\\d+):)?(\\d+):(\\d+)(?:\\.(\\d+))?");
    private static final Pattern DURATION_PATTERN = Pattern.compile(
            "(?:(\\d+)h)?(?:(\\d+)min)?(?:(\\d+)m(?!in))?(?:(\\d+)s)?");

    private final Yaml yaml;

    public ScenarioParser() {
        this.yaml = new Yaml();
    }

    @SuppressWarnings("unchecked")
    public BdtScenario parse(InputStream input) {
        Map<String, Object> raw = yaml.load(input);
        return parse(raw);
    }

    @SuppressWarnings("unchecked")
    public BdtScenario parse(Map<String, Object> raw) {
        String name = (String) raw.get("name");
        String description = (String) raw.getOrDefault("description", "");
        List<String> tags = (List<String>) raw.getOrDefault("tags", Collections.emptyList());
        Map<String, Object> setup = (Map<String, Object>) raw.get("setup");
        List<Map<String, Object>> rawSteps = (List<Map<String, Object>>) raw.get("steps");

        boolean expectedFailure = Boolean.TRUE.equals(raw.get("expected_failure"));

        long baseTimeNanos = parseStartTime(setup);
        List<BdtStep> steps = new ArrayList<>();
        if (rawSteps != null) {
            for (Map<String, Object> rawStep : rawSteps) {
                steps.add(parseStep(rawStep, baseTimeNanos));
            }
        }

        return new BdtScenario(name, description, tags, setup, steps, expectedFailure);
    }

    @SuppressWarnings("unchecked")
    private BdtStep parseStep(Map<String, Object> raw, long baseTimeNanos) {
        String atStr = String.valueOf(raw.get("at"));
        long atNanos = parseRelativeTime(atStr) + baseTimeNanos;

        String action = (String) raw.get("action");
        Map<String, Object> params = (Map<String, Object>) raw.get("params");
        Map<String, Object> venueResponse = (Map<String, Object>) raw.get("venue_response");
        Map<String, Object> expectations = (Map<String, Object>) raw.get("expect");

        return new BdtStep(atNanos, action, params, venueResponse, expectations);
    }

    @SuppressWarnings("unchecked")
    private long parseStartTime(Map<String, Object> setup) {
        if (setup == null) return 0;
        Map<String, Object> parentOrder = (Map<String, Object>) setup.get("parent_order");
        if (parentOrder == null) return 0;

        String startTime = (String) parentOrder.get("start_time");
        if (startTime == null) return 0;

        try {
            java.time.Instant instant = java.time.Instant.parse(startTime);
            return instant.getEpochSecond() * 1_000_000_000L + instant.getNano();
        } catch (Exception e) {
            return 0;
        }
    }

    static long parseRelativeTime(String timeStr) {
        if (timeStr == null || timeStr.isEmpty()) return 0;

        Matcher m = TIME_PATTERN.matcher(timeStr);
        if (m.matches()) {
            long hours = m.group(1) != null ? Long.parseLong(m.group(1)) : 0;
            long minutes = Long.parseLong(m.group(2));
            long seconds = Long.parseLong(m.group(3));
            long nanos = 0;
            if (m.group(4) != null) {
                String fracStr = m.group(4);
                while (fracStr.length() < 9) fracStr += "0";
                nanos = Long.parseLong(fracStr.substring(0, 9));
            }
            return hours * 3_600_000_000_000L + minutes * 60_000_000_000L
                    + seconds * 1_000_000_000L + nanos;
        }

        if (timeStr.startsWith("+")) {
            timeStr = timeStr.substring(1);
            if (timeStr.endsWith("ms")) {
                return Long.parseLong(timeStr.replace("ms", "")) * 1_000_000L;
            }
        }

        return 0;
    }

    public static long parseDuration(String durationStr) {
        if (durationStr == null || durationStr.isEmpty()) return 0;

        long totalNanos = 0;
        Matcher m = DURATION_PATTERN.matcher(durationStr);
        if (m.matches()) {
            if (m.group(1) != null) totalNanos += Long.parseLong(m.group(1)) * 3_600_000_000_000L;
            if (m.group(2) != null) totalNanos += Long.parseLong(m.group(2)) * 60_000_000_000L;
            if (m.group(3) != null) totalNanos += Long.parseLong(m.group(3)) * 60_000_000_000L;
            if (m.group(4) != null) totalNanos += Long.parseLong(m.group(4)) * 1_000_000_000L;
        }

        if (totalNanos == 0) {
            java.util.regex.Matcher hm = Pattern.compile("(\\d+)h(\\d+)m").matcher(durationStr);
            if (hm.matches()) {
                totalNanos = Long.parseLong(hm.group(1)) * 3_600_000_000_000L
                        + Long.parseLong(hm.group(2)) * 60_000_000_000L;
            }
        }

        return totalNanos;
    }
}
