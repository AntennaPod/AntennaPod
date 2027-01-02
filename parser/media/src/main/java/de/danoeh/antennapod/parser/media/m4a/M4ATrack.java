package de.danoeh.antennapod.parser.media.m4a;

import android.util.Log;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

class M4ATrack {
    static final long NO_OFFSET = -1;
    private static final String TAG = "M4ATrack";
    private static final String TYPE_TRACK_HEADER = "tkhd";
    private static final String TYPE_CHAPTER_REFERENCE = "chap";
    private static final String TYPE_MEDIA_HEADER = "mdhd";
    private static final String TYPE_HANDLER = "hdlr";
    private static final String TYPE_TIME_TO_SAMPLE = "stts";
    private static final String TYPE_SAMPLE_TO_CHUNK = "stsc";
    private static final String TYPE_SAMPLE_SIZE = "stsz";
    private static final String TYPE_CHUNK_OFFSET = "stco";
    private static final String TYPE_CHUNK_OFFSET_64 = "co64";
    private static final int HANDLER_TEXT = ByteBuffer.wrap("text".getBytes(StandardCharsets.ISO_8859_1)).getInt();
    private static final int INT_LENGTH = 4;
    private static final int LONG_LENGTH = 8;
    private static final int VERSION_64_BIT_DATES = 1;
    private static final int FULL_BOX_HEADER_LENGTH = 4;
    private static final int DATES_LENGTH_32_BIT = 2 * INT_LENGTH;
    private static final int DATES_LENGTH_64_BIT = 2 * LONG_LENGTH;
    private static final int HANDLER_TYPE_OFFSET = FULL_BOX_HEADER_LENGTH + INT_LENGTH;
    private static final int TABLE_OFFSET = FULL_BOX_HEADER_LENGTH + INT_LENGTH;
    private static final int SAMPLE_SIZE_TABLE_OFFSET = FULL_BOX_HEADER_LENGTH + 2 * INT_LENGTH;
    private static final int TIME_TO_SAMPLE_ENTRY_LENGTH = 2 * INT_LENGTH;
    private static final int SAMPLE_TO_CHUNK_ENTRY_LENGTH = 3 * INT_LENGTH;
    private static final int MAX_SAMPLES = 10000;
    private static final long MILLISECONDS_PER_SECOND = 1000;

    private boolean isValid = true;
    private int id = -1;
    private int[] chapterTrackIds = new int[0];
    private long timescale = 0;
    private int handlerType = 0;
    private long[] sampleDurations;
    private int[] chunkFirstNumbers;
    private int[] chunkSampleCounts;
    private int[] sampleSizes;
    private long[] chunkOffsets;

    boolean needsAtom(String type) {
        if (!isValid) {
            return false;
        }
        boolean isSampleTable = switch (type) {
            case TYPE_TIME_TO_SAMPLE, TYPE_SAMPLE_TO_CHUNK, TYPE_SAMPLE_SIZE,
                 TYPE_CHUNK_OFFSET, TYPE_CHUNK_OFFSET_64 -> true;
            default -> false;
        };
        return !isSampleTable || isTextTrack();
    }

    void parseAtom(String type, ByteBuffer buffer) {
        try {
            switch (type) {
                case TYPE_TRACK_HEADER -> id = readIntAfterDates(buffer);
                case TYPE_CHAPTER_REFERENCE -> chapterTrackIds = readChapterTrackIds(buffer);
                case TYPE_MEDIA_HEADER -> timescale = Integer.toUnsignedLong(readIntAfterDates(buffer));
                case TYPE_HANDLER -> handlerType = buffer.getInt(HANDLER_TYPE_OFFSET);
                case TYPE_TIME_TO_SAMPLE -> sampleDurations = readSampleDurations(buffer);
                case TYPE_SAMPLE_TO_CHUNK -> readSampleToChunk(buffer);
                case TYPE_SAMPLE_SIZE -> sampleSizes = readSampleSizes(buffer);
                case TYPE_CHUNK_OFFSET -> chunkOffsets = readChunkOffsets(buffer, false);
                case TYPE_CHUNK_OFFSET_64 -> chunkOffsets = readChunkOffsets(buffer, true);
                default -> { }
            }
        } catch (IOException | RuntimeException e) {
            Log.d(TAG, "Ignoring track with invalid " + type + ": " + e.getMessage());
            isValid = false;
        }
    }

    int getId() {
        return id;
    }

    int[] getChapterTrackIds() {
        return isValid ? chapterTrackIds : new int[0];
    }

    boolean isUsableChapterTrack() {
        return isValid && isTextTrack() && timescale > 0 && sampleDurations != null
                && chunkFirstNumbers != null && sampleSizes != null && chunkOffsets != null;
    }

    int getSampleCount() {
        return Math.min(sampleDurations.length, sampleSizes.length);
    }

    int getSampleSize(int sample) {
        return sampleSizes[sample];
    }

    long[] getSampleStartTimes() {
        long[] startTimes = new long[getSampleCount()];
        long time = 0;
        for (int i = 0; i < startTimes.length; i++) {
            startTimes[i] = time * MILLISECONDS_PER_SECOND / timescale;
            time += sampleDurations[i];
        }
        return startTimes;
    }

    long[] getSampleOffsets() {
        long[] offsets = new long[getSampleCount()];
        Arrays.fill(offsets, NO_OFFSET);
        int sample = 0;
        for (int chunk = 0; chunk < chunkOffsets.length && sample < offsets.length; chunk++) {
            long offset = chunkOffsets[chunk];
            int samplesInChunk = getSamplesPerChunk(chunk + 1);
            for (int i = 0; i < samplesInChunk && sample < offsets.length; i++) {
                offsets[sample] = offset;
                offset += sampleSizes[sample];
                sample++;
            }
        }
        return offsets;
    }

    private boolean isTextTrack() {
        return handlerType == HANDLER_TEXT;
    }

    private int getSamplesPerChunk(int chunkNumber) {
        int samples = 0;
        for (int i = 0; i < chunkFirstNumbers.length && chunkFirstNumbers[i] <= chunkNumber; i++) {
            samples = chunkSampleCounts[i];
        }
        return samples;
    }

    private static int readIntAfterDates(ByteBuffer buffer) {
        boolean has64BitDates = buffer.get(0) == VERSION_64_BIT_DATES;
        int datesLength = has64BitDates ? DATES_LENGTH_64_BIT : DATES_LENGTH_32_BIT;
        return buffer.getInt(FULL_BOX_HEADER_LENGTH + datesLength);
    }

    private static int[] readChapterTrackIds(ByteBuffer buffer) {
        int[] ids = new int[buffer.remaining() / INT_LENGTH];
        buffer.asIntBuffer().get(ids);
        return ids;
    }

    private static int readEntryCount(ByteBuffer buffer, int entryLength) throws IOException {
        int count = buffer.getInt(FULL_BOX_HEADER_LENGTH);
        int available = (buffer.capacity() - TABLE_OFFSET) / entryLength;
        if (count < 0 || count > available) {
            throw new IOException("Invalid number of table entries: " + count);
        }
        buffer.position(TABLE_OFFSET);
        return count;
    }

    private static long[] readSampleDurations(ByteBuffer buffer) throws IOException {
        int entryCount = readEntryCount(buffer, TIME_TO_SAMPLE_ENTRY_LENGTH);
        long[] entrySampleCounts = new long[entryCount];
        long[] entryDurations = new long[entryCount];
        long totalSamples = 0;
        for (int i = 0; i < entryCount; i++) {
            entrySampleCounts[i] = Integer.toUnsignedLong(buffer.getInt());
            entryDurations[i] = Integer.toUnsignedLong(buffer.getInt());
            totalSamples += entrySampleCounts[i];
        }
        if (totalSamples > MAX_SAMPLES) {
            throw new IOException("Too many samples: " + totalSamples);
        }
        long[] durations = new long[(int) totalSamples];
        int sample = 0;
        for (int i = 0; i < entryCount; i++) {
            Arrays.fill(durations, sample, sample + (int) entrySampleCounts[i], entryDurations[i]);
            sample += (int) entrySampleCounts[i];
        }
        return durations;
    }

    private void readSampleToChunk(ByteBuffer buffer) throws IOException {
        int entryCount = readEntryCount(buffer, SAMPLE_TO_CHUNK_ENTRY_LENGTH);
        int[] firstNumbers = new int[entryCount];
        int[] sampleCounts = new int[entryCount];
        for (int i = 0; i < entryCount; i++) {
            firstNumbers[i] = buffer.getInt();
            sampleCounts[i] = buffer.getInt();
            buffer.getInt();
        }
        chunkFirstNumbers = firstNumbers;
        chunkSampleCounts = sampleCounts;
    }

    private static int[] readSampleSizes(ByteBuffer buffer) throws IOException {
        int sampleSize = buffer.getInt(FULL_BOX_HEADER_LENGTH);
        int sampleCount = buffer.getInt(FULL_BOX_HEADER_LENGTH + INT_LENGTH);
        if (sampleCount < 0 || sampleCount > MAX_SAMPLES) {
            throw new IOException("Invalid number of samples: " + sampleCount);
        }
        int[] sizes = new int[sampleCount];
        if (sampleSize != 0) {
            Arrays.fill(sizes, sampleSize);
            return sizes;
        }
        if (sampleCount > (buffer.capacity() - SAMPLE_SIZE_TABLE_OFFSET) / INT_LENGTH) {
            throw new IOException("Sample size table is too short");
        }
        buffer.position(SAMPLE_SIZE_TABLE_OFFSET);
        buffer.asIntBuffer().get(sizes);
        return sizes;
    }

    private static long[] readChunkOffsets(ByteBuffer buffer, boolean isLarge) throws IOException {
        int entryCount = readEntryCount(buffer, isLarge ? LONG_LENGTH : INT_LENGTH);
        long[] offsets = new long[entryCount];
        for (int i = 0; i < entryCount; i++) {
            offsets[i] = isLarge ? buffer.getLong() : Integer.toUnsignedLong(buffer.getInt());
        }
        return offsets;
    }
}
