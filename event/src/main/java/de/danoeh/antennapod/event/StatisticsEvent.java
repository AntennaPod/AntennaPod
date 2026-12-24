package de.danoeh.antennapod.event;

public class StatisticsEvent {
    private final boolean statisticsReset;

    public StatisticsEvent() {
        this(false);
    }

    public StatisticsEvent(boolean statisticsReset) {
        this.statisticsReset = statisticsReset;
    }

    public boolean isStatisticsReset() {
        return statisticsReset;
    }
}
