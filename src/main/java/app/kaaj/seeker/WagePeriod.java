package app.kaaj.seeker;

/** What an expected wage is counted per: a day's work or a month's. */
public enum WagePeriod {
    DAILY, MONTHLY;

    /** Working days in a month (context file §15, decision 23): a day's wage × 26 is its monthly amount. */
    public static final int WORKING_DAYS = 26;

    /**
     * The wage as a monthly amount, so day and month wages can be compared: job posts keep it as
     * {@code job.wage_monthly_max} (M2-3), search filters and sorts by it (M2-1), and matching compares it (M3-1).
     */
    public int monthly(int amount) {
        return this == DAILY ? amount * WORKING_DAYS : amount;
    }
}
