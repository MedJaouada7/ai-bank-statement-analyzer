package com.medj.ai_bank_statement_analyzer.evaluation.domain;

/**
 * A proportion with its 95% Wilson score interval.
 *
 * <p>With a hundred items an accuracy of 45% could really be anything from about 36% to 55%. The
 * interval makes that visible, so a small difference between two configurations is not mistaken for
 * a result.
 *
 * @param successes how many items count
 * @param total how many items were considered
 */
public record Rate(int successes, int total) {

    private static final double Z = 1.96;

    /** The proportion, 0 when there are no items. */
    public double value() {
        return total == 0 ? 0 : (double) successes / total;
    }

    /** The lower end of the 95% interval. */
    public double low() {
        return total == 0 ? 0 : Math.max(0, center() - halfWidth());
    }

    /** The upper end of the 95% interval. */
    public double high() {
        return total == 0 ? 0 : Math.min(1, center() + halfWidth());
    }

    private double center() {
        double z2 = Z * Z;
        return (value() + z2 / (2.0 * total)) / (1 + z2 / total);
    }

    private double halfWidth() {
        double z2 = Z * Z;
        double p = value();
        return Z * Math.sqrt(p * (1 - p) / total + z2 / (4.0 * total * total)) / (1 + z2 / total);
    }
}
