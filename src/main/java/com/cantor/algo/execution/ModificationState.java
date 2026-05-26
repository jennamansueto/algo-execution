package com.cantor.algo.execution;

public enum ModificationState {
    IDLE,
    CANCELLING,
    EVALUATING,
    ACCEPTING,
    REJECTING,
    ROLLING_BACK
}
