package com.sellside.algo.bdt;

import java.util.List;

public class BdtResult {

    private final String scenarioName;
    private final List<BdtAssertion> assertionResults;

    public BdtResult(String scenarioName, List<BdtAssertion> assertionResults) {
        this.scenarioName = scenarioName;
        this.assertionResults = assertionResults;
    }

    public String getScenarioName() {
        return scenarioName;
    }

    public List<BdtAssertion> getAssertionResults() {
        return assertionResults;
    }

    public boolean allPassed() {
        return assertionResults.stream().allMatch(BdtAssertion::isPassed);
    }

    public List<BdtAssertion> getFailures() {
        return assertionResults.stream().filter(a -> !a.isPassed()).toList();
    }

    @Override
    public String toString() {
        long passed = assertionResults.stream().filter(BdtAssertion::isPassed).count();
        long failed = assertionResults.size() - passed;
        return String.format("BdtResult{scenario='%s', passed=%d, failed=%d}", scenarioName, passed, failed);
    }
}
