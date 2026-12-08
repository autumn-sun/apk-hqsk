package gc.cp.jsj.feature.recipe.data.model;

/** Full calendar date, rather than just day-of-month, determines whether a saved record is current. */
public record DailyWaterRecord(String date, int mask) {
    public int maskOn(String today) { return today.equals(date) ? mask & 255 : 0; }
}
