package de.danoeh.antennapod.playback.service;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import androidx.media3.common.Player;
import androidx.media3.session.MediaLibraryService;
import de.danoeh.antennapod.event.playback.PlaybackPositionEvent;
import de.danoeh.antennapod.event.playback.SleepTimerUpdatedEvent;
import de.danoeh.antennapod.model.playback.TimerValue;
import de.danoeh.antennapod.playback.service.internal.EpisodeSleepTimer;
import de.danoeh.antennapod.playback.service.internal.MediaLibrarySessionCallback;
import de.danoeh.antennapod.playback.service.internal.SleepTimer;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.SleepTimerPreferences;
import org.greenrobot.eventbus.EventBus;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowSensor;
import org.robolectric.shadows.ShadowSensorManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@RunWith(RobolectricTestRunner.class)
public class Media3PlaybackServiceSleepTimerTest {
    private Context context;
    private ShadowSensorManager shadowSensorManager;
    private Media3PlaybackService service;
    private Player mockPlayer;
    private SleepTimer activeTimer;

    @Before
    public void setUp() throws Exception {
        context = RuntimeEnvironment.getApplication();
        PlaybackPreferences.init(context);
        SleepTimerPreferences.init(context);
        SleepTimerPreferences.setShakeToReset(true);
        SleepTimerPreferences.setVibrate(false);
        EventBus.getDefault().removeAllStickyEvents();

        SensorManager sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        shadowSensorManager = Shadows.shadowOf(sensorManager);
        shadowSensorManager.addSensor(ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER));

        service = new Media3PlaybackService();
        mockPlayer = mock(Player.class);
        setField(service, "player", mockPlayer);
        setField(service, "mediaSession", mock(MediaLibraryService.MediaLibrarySession.class));
        setField(service, "sessionCallback", mock(MediaLibrarySessionCallback.class));
        EventBus.getDefault().register(service);
    }

    @After
    public void tearDown() {
        if (EventBus.getDefault().isRegistered(service)) {
            EventBus.getDefault().unregister(service);
        }
        if (activeTimer != null && EventBus.getDefault().isRegistered(activeTimer)) {
            activeTimer.stop();
        }
        activeTimer = null;
        EventBus.getDefault().removeAllStickyEvents();
    }

    @Test
    public void episodeSleepTimerSeekToEndAndFinishLeavesNoZombieOrDanglingRef() throws Exception {
        EpisodeSleepTimer timer = new EpisodeSleepTimer(context);
        activeTimer = timer;
        setField(service, "sleepTimer", timer);
        timer.start(1);

        // Seeking to duration (e.g. Skip Ending) must not prematurely expire or orphan the timer.
        EventBus.getDefault().post(new PlaybackPositionEvent(60_000, 60_000));
        verify(mockPlayer, never()).pause();
        assertNotNull(getField(service, "sleepTimer"));

        // Completing playback stops the episode sleep timer and clears Media3PlaybackService.sleepTimer.
        Method handlePlaybackEnded = Media3PlaybackService.class.getDeclaredMethod("handlePlaybackEnded");
        handlePlaybackEnded.setAccessible(true);
        handlePlaybackEnded.invoke(service);

        assertNull(getField(service, "sleepTimer"));
        assertFalse(EventBus.getDefault().isRegistered(timer));
        assertEquals(0, shadowSensorManager.getListeners().size());
        SleepTimerUpdatedEvent sticky = EventBus.getDefault().getStickyEvent(SleepTimerUpdatedEvent.class);
        assertNotNull(sticky);
        assertTrue(sticky.isCancelled());

        // Subsequent episode playback must not receive ghost fade-outs from the finished timer.
        org.mockito.Mockito.reset(mockPlayer);
        EventBus.getDefault().post(new PlaybackPositionEvent(55_000, 60_000));
        verify(mockPlayer, never()).setVolume(anyFloat());
    }

    @Test
    public void onSleepTimerUpdatedOverStopsActiveTimerBeforeClearingRef() throws Exception {
        EpisodeSleepTimer timer = new EpisodeSleepTimer(context);
        activeTimer = timer;
        setField(service, "sleepTimer", timer);
        timer.start(1);

        EventBus.getDefault().post(SleepTimerUpdatedEvent.updated(new TimerValue(1, 0)));

        verify(mockPlayer).pause();
        assertNull(getField(service, "sleepTimer"));
        assertFalse(EventBus.getDefault().isRegistered(timer));
        assertEquals(0, shadowSensorManager.getListeners().size());
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = Media3PlaybackService.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static Object getField(Object target, String name) throws Exception {
        Field field = Media3PlaybackService.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }
}
