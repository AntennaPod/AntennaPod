package de.test.antennapod.ui;

import android.content.Intent;
import androidx.test.espresso.intent.rule.IntentsTestRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.activity.MainActivity;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.ui.screen.feed.FeedInfoFragment;
import de.test.antennapod.EspressoTestUtils;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static de.test.antennapod.EspressoTestUtils.waitForViewGlobally;

@RunWith(AndroidJUnit4.class)
public class FeedInfoFragmentTest {
    @Rule
    public IntentsTestRule<MainActivity> activityRule = new IntentsTestRule<>(MainActivity.class, false, false);

    @Before
    public void setUp() {
        EspressoTestUtils.clearPreferences();
        EspressoTestUtils.clearDatabase();
        activityRule.launchActivity(new Intent());
    }

    @Test
    public void testStatisticsClickBeforeFeedIsLoaded() {
        Feed feed = new Feed("http://example.com/feed", null, "Feed");
        feed.setId(12345); // Does not exist, to simulate slow loading times
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> activityRule.getActivity()
                .loadChildFragment(FeedInfoFragment.newInstance(feed)));
        waitForViewGlobally(withId(R.id.statisticsFragmentContainer), 5000);

        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> activityRule.getActivity()
                .findViewById(R.id.statisticsFragmentContainer).performClick());

        waitForViewGlobally(withText(R.string.please_wait_for_data), 5000);
    }
}
