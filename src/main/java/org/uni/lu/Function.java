package org.uni.lu;

public record Function(FUNCTION_TYPE functionType, int valueOne, int valueTwo) {

    public enum FUNCTION_TYPE {
        ADD,
        SUBTRACT
    }

    public int solve() {
        return switch (functionType) {
            case ADD -> valueOne + valueTwo;
            case SUBTRACT -> valueOne - valueTwo;
        };
    }

    /**
     * Generates a message digest
     *
     * @return The hex string for the current message
     */
    public String canonical() {
        return functionType.name() + "|" + valueOne + "|" + valueTwo;
    }

    @Override
    public String toString() {
        return "Function{" +
                "functionType=" + functionType +
                ", valueOne=" + valueOne +
                ", valueTwo=" + valueTwo +
                ", solved=" + solve() +
                '}';
    }
}
