package com.sellside.algo.bdt;

import java.util.List;
import java.util.Map;

public class BdtScenario {

    private final String name;
    private final String description;
    private final List<String> tags;
    private final Map<String, Object> setup;
    private final List<BdtStep> steps;
    private final boolean expectedFailure;

    public BdtScenario(String name, String description, List<String> tags,
                       Map<String, Object> setup, List<BdtStep> steps) {
        this(name, description, tags, setup, steps, false);
    }

    public BdtScenario(String name, String description, List<String> tags,
                       Map<String, Object> setup, List<BdtStep> steps, boolean expectedFailure) {
        this.name = name;
        this.description = description;
        this.tags = tags;
        this.setup = setup;
        this.steps = steps;
        this.expectedFailure = expectedFailure;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public List<String> getTags() {
        return tags;
    }

    public Map<String, Object> getSetup() {
        return setup;
    }

    public List<BdtStep> getSteps() {
        return steps;
    }

    public boolean isExpectedFailure() {
        return expectedFailure;
    }
}
