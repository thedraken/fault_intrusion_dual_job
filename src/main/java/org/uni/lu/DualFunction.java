package org.uni.lu;

public record DualFunction(Function first, Function.FUNCTION_TYPE secondType, int secondValue) {

    public Function buildSecond(int firstResult) {
        return new Function(secondType, firstResult, secondValue);
    }

    public int expectedResult() {
        return buildSecond(first.solve()).solve();
    }

    public String canonical() {
        return first.canonical() + "|" + secondType.name() + "|" + secondValue;
    }

    @Override
    public String toString() {
        return "DualFunction{" +
                "first=" + first.canonical() +
                ", second=" + secondType + "(F1, " + secondValue + ")" +
                ", expected=" + expectedResult() +
                '}';
    }
}
