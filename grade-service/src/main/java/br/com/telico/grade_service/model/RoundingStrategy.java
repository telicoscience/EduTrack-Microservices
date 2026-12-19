package br.com.telico.grade_service.model;

import java.math.RoundingMode;

public enum RoundingStrategy {
    HALF_UP(RoundingMode.HALF_UP),
    HALF_EVEN(RoundingMode.HALF_EVEN),
    DOWN(RoundingMode.DOWN),
    UP(RoundingMode.UP);

    private final RoundingMode roundingMode;

    RoundingStrategy(RoundingMode roundingMode) {
        this.roundingMode = roundingMode;
    }

    public RoundingMode toRoundingMode() {
        return roundingMode;
    }
}
