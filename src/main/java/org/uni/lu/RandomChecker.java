package org.uni.lu;

import java.util.Random;

public class RandomChecker {

    private final Random random;

    public RandomChecker() {
        random = new Random();
    }

    @SuppressWarnings("unused")
    public RandomChecker(long seedValue) {
        random = new Random(seedValue);
    }

    public double randomValue() {
        return random.nextDouble();
    }

    public int randomIntValue(int bound) {
        return random.nextInt(bound);
    }
}
