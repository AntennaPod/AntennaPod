package de.danoeh.antennapod.net.download.service.feed;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class NewEpisodesNotificationTest {

    @Test
    public void testCountNewEpisodes() {
        assertEquals(0, NewEpisodesNotification.countNewEpisodes(3, 3));
        assertEquals(1, NewEpisodesNotification.countNewEpisodes(3, 4));
        assertEquals(2, NewEpisodesNotification.countNewEpisodes(0, 2));
        assertEquals(0, NewEpisodesNotification.countNewEpisodes(4, 3));
    }
}
