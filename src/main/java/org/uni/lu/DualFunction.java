package org.uni.lu;

public class DualFunction {

    private final Function first;
    private final Function.FUNCTION_TYPE secondType;
    private final int secondValue;

    public DualFunction(Function first, Function.FUNCTION_TYPE secondType, int secondValue) {
        this.first = first;
        this.secondType = secondType;
        this.secondValue = secondValue;
    }

    public Function getFirst() {
        return first;
    }

    public Function.FUNCTION_TYPE getSecondType() {
        return secondType;
    }

    public int getSecondValue() {
        return secondValue;
    }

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
