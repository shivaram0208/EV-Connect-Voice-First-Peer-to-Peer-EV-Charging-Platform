package com.evconnect.util;

public final class ChargeCalculator {
    public static final double EFFICIENCY = 0.90;

    private ChargeCalculator() {}

    public record Estimate(double energyKwh, int minutes, double cost) {}

    /** Time and cost to charge a battery from one percentage to another. */
    public static Estimate toTarget(double batteryKwh, int fromPct, int toPct,
                                    double chargerKw, double vehicleMaxKw, double pricePerKwh) {
        if (batteryKwh <= 0 || chargerKw <= 0 || fromPct < 0 || toPct > 100 || toPct <= fromPct) {
            throw new IllegalArgumentException("Check battery size, charger power and percentages");
        }
        double stored = batteryKwh * (toPct - fromPct) / 100.0;
        double drawn = stored / EFFICIENCY;
        double power = effectivePower(chargerKw, vehicleMaxKw);
        int minutes = (int) Math.ceil(drawn / power * 60);
        return new Estimate(round(drawn), minutes, round(drawn * pricePerKwh));
    }

    /** Energy and cost for a booked slot, capped at 80% of the battery. */
    public static Estimate forDuration(int minutes, double chargerKw, double vehicleMaxKw,
                                       double batteryKwh, double pricePerKwh) {
        double energy = effectivePower(chargerKw, vehicleMaxKw) * minutes / 60.0;
        if (batteryKwh > 0) energy = Math.min(energy, batteryKwh * 0.8 / EFFICIENCY);
        return new Estimate(round(energy), minutes, round(energy * pricePerKwh));
    }

    public static double effectivePower(double chargerKw, double vehicleMaxKw) {
        return vehicleMaxKw > 0 ? Math.min(chargerKw, vehicleMaxKw) : chargerKw;
    }

    public static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
