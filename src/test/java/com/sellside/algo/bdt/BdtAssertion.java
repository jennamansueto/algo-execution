package com.sellside.algo.bdt;

public class BdtAssertion {

    private final String field;
    private final Object expectedValue;
    private Object actualValue;
    private boolean passed;
    private String failureMessage;

    public BdtAssertion(String field, Object expectedValue) {
        this.field = field;
        this.expectedValue = expectedValue;
        this.passed = false;
    }

    public void evaluate(Object actual) {
        this.actualValue = actual;
        if (expectedValue == null && actual == null) {
            passed = true;
        } else if (expectedValue instanceof Number && actual instanceof Number) {
            passed = ((Number) expectedValue).longValue() == ((Number) actual).longValue();
        } else if (expectedValue instanceof Boolean && actual instanceof Boolean) {
            passed = expectedValue.equals(actual);
        } else if (expectedValue != null) {
            passed = expectedValue.toString().equals(String.valueOf(actual));
        } else {
            passed = false;
        }

        if (!passed) {
            failureMessage = String.format("Assertion failed for '%s': expected=%s, actual=%s",
                    field, expectedValue, actualValue);
        }
    }

    public String getField() {
        return field;
    }

    public Object getExpectedValue() {
        return expectedValue;
    }

    public Object getActualValue() {
        return actualValue;
    }

    public boolean isPassed() {
        return passed;
    }

    public String getFailureMessage() {
        return failureMessage;
    }

    public String describe() {
        if (passed) {
            return String.format("PASS: %s = %s", field, actualValue);
        }
        return failureMessage;
    }
}
