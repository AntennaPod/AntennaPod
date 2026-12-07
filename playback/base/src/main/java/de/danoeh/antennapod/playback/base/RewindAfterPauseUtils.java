package de.danoeh.antennapod.playback.base;

import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.playback.Playable;

import java.util.concurrent.TimeUnit;

/**
 * This class calculates the proper rewind time after the pause and resume.
 * <p>
 * User might lose context if he/she pauses and resumes the media after longer time.
 * Media file should be "rewinded" x seconds after user resumes the playback.
 */
public abstract class RewindAfterPauseUtils {
    public static final long ELAPSED_TIME_FOR_SHORT_REWIND = TimeUnit.MINUTES.toMillis(1);
    public static final long ELAPSED_TIME_FOR_MEDIUM_REWIND = TimeUnit.HOURS.toMillis(1);
    public static final long ELAPSED_TIME_FOR_LONG_REWIND = TimeUnit.DAYS.toMillis(1);

    public static final long MINIMUM_REWIND = TimeUnit.MILLISECONDS.toMillis(800);
    public static final long SHORT_REWIND = TimeUnit.SECONDS.toMillis(3);
    public static final long MEDIUM_REWIND = TimeUnit.SECONDS.toMillis(10);
    public static final long LONG_REWIND = TimeUnit.SECONDS.toMillis(20);

    /**
     * @param currentPosition  current position in a media file in ms
     * @param lastPlayedTimeStatistics  timestamp when was media paused
     * @param playable  media being rewound; used to avoid rewinding past a configured skip-intro position
     * @return  new rewinded position for playback in milliseconds
     */
    public static int calculatePositionWithRewind(int currentPosition, long lastPlayedTimeStatistics,
                                                    Playable playable) {
        if (currentPosition > 0 && lastPlayedTimeStatistics > 0) {
            long elapsedTime = System.currentTimeMillis() - lastPlayedTimeStatistics;
            long rewindTime = 0;

            if (elapsedTime > ELAPSED_TIME_FOR_LONG_REWIND) {
                rewindTime = LONG_REWIND;
            } else if (elapsedTime > ELAPSED_TIME_FOR_MEDIUM_REWIND) {
                rewindTime = MEDIUM_REWIND;
            } else if (elapsedTime > ELAPSED_TIME_FOR_SHORT_REWIND) {
                rewindTime = SHORT_REWIND;
            } else if (elapsedTime > 0) {
                rewindTime = MINIMUM_REWIND;
            }

            int newPosition = currentPosition - (int) rewindTime;

            return Math.max(newPosition, Math.min(currentPosition, getSkipIntroPosition(playable)));
        } else {
            return currentPosition;
        }
    }

    private static int getSkipIntroPosition(Playable playable) {
        if (!(playable instanceof FeedMedia)) {
            return 0;
        }
        FeedMedia feedMedia = (FeedMedia) playable;
        if (feedMedia.getItem() == null || feedMedia.getItem().getFeed() == null
                || feedMedia.getItem().getFeed().getPreferences() == null) {
            return 0;
        }
        return feedMedia.getItem().getFeed().getPreferences().getFeedSkipIntro() * 1000;
    }
}
