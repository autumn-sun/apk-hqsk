package gc.cp.jsj.feature.recipe;

import gc.cp.jsj.feature.recipe.health.HealthCalculations;
import gc.cp.jsj.feature.recipe.data.model.DailyWaterRecord;
import org.junit.Test;
import static org.junit.Assert.*;

public final class HealthCalculationsTest {
    @Test public void bmiCalculationAndThresholdsMatchTheExistingFeature() {
        assertEquals(21.22449, HealthCalculations.bmi(175, 65), .00001);
        assertEquals(HealthCalculations.BmiCategory.LOW, HealthCalculations.category(18.49));
        assertEquals(HealthCalculations.BmiCategory.NORMAL, HealthCalculations.category(18.5));
        assertEquals(HealthCalculations.BmiCategory.HIGH, HealthCalculations.category(24));
        assertEquals(HealthCalculations.BmiCategory.OBESE, HealthCalculations.category(28));
    }
    @Test public void invalidNumericInputsNeverShowInfiniteOrNanResults() {
        for (double height : new double[]{0, -1, 99, 251, Double.NaN, Double.POSITIVE_INFINITY})
            assertThrows(IllegalArgumentException.class, () -> HealthCalculations.bmi(height, 65));
        for (double weight : new double[]{0, -1, 19, 301, Double.NaN, Double.POSITIVE_INFINITY})
            assertThrows(IllegalArgumentException.class, () -> HealthCalculations.bmi(175, weight));
    }
    @Test public void waterRecordsCountOnlyEightCupsAndResetAcrossMonthOrYear() {
        assertEquals(0, HealthCalculations.waterMl(0)); assertEquals(500, HealthCalculations.waterMl(5)); assertEquals(2000, HealthCalculations.waterMl(-1));
        assertEquals(5, new DailyWaterRecord("2026-12-08", 5).maskOn("2026-12-08"));
        assertEquals(0, new DailyWaterRecord("2026-11-08", 255).maskOn("2026-12-08"));
        assertEquals(0, new DailyWaterRecord("2025-12-08", 255).maskOn("2026-12-08"));
    }
}
