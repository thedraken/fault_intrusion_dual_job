package org.uni.lu.devices;

import org.uni.lu.DualFunction;

public record CompletedRequest(DualFunction function, Long timestamp, int result, long round) {

    public boolean isCorrect() {
        return result == function.expectedResult();
    }
}
