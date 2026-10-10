package com.learnforfree.service;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** Turns the time zone a browser reports into a usable zone. Bad input falls back to UTC. */
public final class TimeZones {

    private static final int MAX_LENGTH = 64;

    private TimeZones() {
    }

    public static ZoneId parseOrUtc(String value) {
        if (value == null || value.isBlank() || value.length() > MAX_LENGTH) return ZoneOffset.UTC;
        try {
            return ZoneId.of(value.strip());
        } catch (DateTimeException e) {
            return ZoneOffset.UTC;
        }
    }
}
