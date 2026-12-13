package org.uni.lu;

public record Timeouts(long client, long request, long downstream) {

    public static Timeouts defaults() {
        return new Timeouts(400, 150, 300);
    }
}
