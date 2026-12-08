package gc.cp.jsj.feature.recipe.health;

public final class HealthCalculations {
    public enum BmiCategory { LOW, NORMAL, HIGH, OBESE }
    private HealthCalculations() {}
    public static double bmi(double heightCm, double weightKg) {
        if (!Double.isFinite(heightCm) || !Double.isFinite(weightKg) || heightCm < 100 || heightCm > 250 || weightKg < 20 || weightKg > 300)
            throw new IllegalArgumentException("Invalid height or weight");
        return weightKg / Math.pow(heightCm / 100d, 2);
    }
    public static BmiCategory category(double bmi) {
        return bmi < 18.5 ? BmiCategory.LOW : bmi < 24 ? BmiCategory.NORMAL : bmi < 28 ? BmiCategory.HIGH : BmiCategory.OBESE;
    }
    public static int waterMl(int mask) { return Integer.bitCount(mask & 255) * 250; }
}
