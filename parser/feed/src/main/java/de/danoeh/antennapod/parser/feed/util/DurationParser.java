package de.danoeh.antennapod.parser.feed.util;

import static java.util.concurrent.TimeUnit.HOURS;
import static java.util.concurrent.TimeUnit.MINUTES;
import static java.util.concurrent.TimeUnit.SECONDS;

public class DurationParser {
    public static long inMillis(String durationStr) throws NumberFormatException {
        String[] parts = durationStr.trim().split(":");

        if (parts.length == 1) {
            return toMillis(parts[0]);
        } else if (parts.length == 2) {
            return toMillis("0", parts[0], parts[1]);
        } else if (parts.length == 3) {
            return toMillis(parts[0], parts[1], parts[2]);
        } else {
            throw new NumberFormatException();
        }
    }

    private static long toMillis(String hours, String minutes, String seconds) {
        return HOURS.toMillis(Long.parseLong(hours))
                + MINUTES.toMillis(Long.parseLong(minutes))
                + toMillis(seconds);
    }

    private static long toMillis(String seconds) {
        int dotIndex = seconds.indexOf('.');
        if (dotIndex < 0) {
            return SECONDS.toMillis(Long.parseLong(seconds));
        }
        // Parse the fraction as text, float 1.29 is slightly less than 1.29 and loses 1ms
        String wholePart = seconds.substring(0, dotIndex);
        String fractionPart = seconds.substring(dotIndex + 1);
        boolean negative = wholePart.startsWith("-");
        long wholeSeconds = wholePart.isEmpty() || wholePart.equals("-") || wholePart.equals("+")
                ? 0 : Long.parseLong(wholePart);
        String millisText = (fractionPart + "000").substring(0, 3);
        long millis = millisText.isEmpty() ? 0 : Long.parseLong(millisText);
        long result = SECONDS.toMillis(Math.abs(wholeSeconds)) + millis;
        return negative ? -result : result;
    }
}
