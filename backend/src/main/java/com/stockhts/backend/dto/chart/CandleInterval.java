package com.stockhts.backend.dto.chart;

public enum CandleInterval {
    M1("1m"),
    M5("5m"),
    M15("15m"),
    D1("1d"),
    W1("1w"),
    MO1("1mo");

    private final String wire;

    CandleInterval(String wire) {
        this.wire = wire;
    }

    public String wire() {
        return wire;
    }

    public boolean isMinuteBased() {
        return this == M1 || this == M5 || this == M15;
    }

    public int minuteSpan() {
        return switch (this) {
            case M1 -> 1;
            case M5 -> 5;
            case M15 -> 15;
            default -> 0;
        };
    }

    public static CandleInterval fromWire(String value) {
        if (value == null || value.isBlank()) {
            return M1;
        }
        String normalized = value.trim().toLowerCase();
        for (CandleInterval interval : values()) {
            if (interval.wire.equals(normalized)) {
                return interval;
            }
        }
        throw new IllegalArgumentException("Unsupported interval: " + value);
    }
}
