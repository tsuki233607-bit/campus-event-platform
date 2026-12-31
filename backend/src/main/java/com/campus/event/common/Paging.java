package com.campus.event.common;

/** Normalises user-supplied page/size parameters so every list endpoint has the same bounds. */
public final class Paging {

    public static final int MAX_SIZE = 50;
    public static final int MAX_PAGE = 100_000;

    private Paging() {
    }

    public static int page(Integer raw) {
        if (raw == null || raw < 1) {
            return 1;
        }
        return Math.min(raw, MAX_PAGE);
    }

    public static int size(Integer raw, int defaultSize) {
        if (raw == null) {
            return defaultSize;
        }
        return Math.min(MAX_SIZE, Math.max(1, raw));
    }

    public static int offset(int page, int size) {
        return (page - 1) * size;
    }
}
