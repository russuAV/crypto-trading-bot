package com.github.russuav.cryptotradingbot.util;

import java.util.concurrent.atomic.AtomicInteger;

public class RequestCounter {
    private static final AtomicInteger counter = new AtomicInteger(0);

    public static void increment() {
        counter.incrementAndGet();
    }

    public static int get() {
        return counter.get();
    }

    public static void reset() {
        counter.set(0);
    }
}