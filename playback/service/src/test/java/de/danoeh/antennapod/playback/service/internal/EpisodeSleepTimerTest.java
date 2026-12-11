package de.danoeh.antennapod.playback.service.internal;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import de.danoeh.antennapod.event.playback.PlaybackPositionEvent;
import de.danoeh.antennapod.event.playback.SleepTimerUpdatedEvent;
import de.danoeh.antennapod.storage.preferences.SleepTimerPreferences;
import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowSensor;
import org.robolectric.shadows.ShadowSensorManager;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class EpisodeSleepTimerTest {
    private Context context;
    private ShadowSensorManager shadowSensorManager;
    private EpisodeSleepTimer timer;
    private List<SleepTimerUpdatedEvent> receivedEvents;
    private EventRecorder recorder;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        SleepTimerPreferences.init(context);
        SleepTimerPreferences.setShakeToReset(true);
        SleepTimerPreferences.setVibrate(false);
        EventBus.getDefault().removeAllStickyEvents();

        SensorManager sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        shadowSensorManager = Shadows.shadowOf(sensorManager);
        shadowSensorManager.addSensor(ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER));

        receivedEvents = new ArrayList<>();
        recorder = new EventRecorder(receivedEvents);
        EventBus.getDefault().register(recorder);
        timer = new EpisodeSleepTimer(context);
    }

    @After
    public void tearDown() {
        if (EventBus.getDefault().isRegistered(recorder)) {
            EventBus.getDefault().unregister(recorder);
        }
        if (timer != null && EventBus.getDefault().isRegistered(timer)) {
            timer.stop();
        }
        EventBus.getDefault().removeAllStickyEvents();
    }

    @Test
    public void doesNotEmitOverEventWhenPositionReachesDuration() {
        timer.start(1);
        receivedEvents.clear();

        EventBus.getDefault().post(new PlaybackPositionEvent(60_000, 60_000));

        assertTrue(receivedEvents.isEmpty());
        assertEquals(0, shadowSensorManager.getListeners().size());
        assertTrue(timer.isActive());
    }

    @Test
    public void emitsRemainingEpisodeTimeDuringLastTenSeconds() {
        timer.start(1);
        receivedEvents.clear();

        EventBus.getDefault().post(new PlaybackPositionEvent(55_000, 60_000));

        assertEquals(1, receivedEvents.size());
        SleepTimerUpdatedEvent event = receivedEvents.get(0);
        assertFalse(event.isOver());
        assertFalse(event.isCancelled());
        assertEquals(5_000, event.getMillisTimeLeft());
    }

    @Test
    public void stopsAndUnregistersWhenLastEpisodeFinishes() {
        timer.start(1);
        EventBus.getDefault().post(new PlaybackPositionEvent(55_000, 60_000));

        timer.episodeFinishedPlayback();
        assertFalse(timer.shouldContinueToNextEpisode());

        assertFalse(timer.isActive());
        assertFalse(EventBus.getDefault().isRegistered(timer));
        assertEquals(0, shadowSensorManager.getListeners().size());
        SleepTimerUpdatedEvent sticky = EventBus.getDefault().getStickyEvent(SleepTimerUpdatedEvent.class);
        assertNotNull(sticky);
        assertTrue(sticky.isCancelled());
    }

    public static class EventRecorder {
        private final List<SleepTimerUpdatedEvent> events;

        EventRecorder(List<SleepTimerUpdatedEvent> events) {
            this.events = events;
        }

        @Subscribe
        public void onSleepTimerUpdated(SleepTimerUpdatedEvent event) {
            events.add(event);
        }
    }
}
