package de.danoeh.antennapod.parser.media.m4a;

import android.util.Log;

import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import de.danoeh.antennapod.model.feed.Chapter;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class M4AChapterReader extends M4AReader {
    private static final String TAG = "M4AChapterReader";
    private static final String ATOM_NERO_CHAPTERS = "moov.udta.chpl";
    private static final String ATOM_TRACK = "moov.trak";
    private static final String ATOM_TRACK_HEADER = "moov.trak.tkhd";
    private static final String ATOM_CHAPTER_REFERENCE = "moov.trak.tref.chap";
    private static final String ATOM_MEDIA_HEADER = "moov.trak.mdia.mdhd";
    private static final String ATOM_HANDLER = "moov.trak.mdia.hdlr";
    private static final String ATOM_SAMPLE_TABLE = "moov.trak.mdia.minf.stbl";
    private static final String ATOM_TIME_TO_SAMPLE = ATOM_SAMPLE_TABLE + ".stts";
    private static final String ATOM_SAMPLE_TO_CHUNK = ATOM_SAMPLE_TABLE + ".stsc";
    private static final String ATOM_SAMPLE_SIZE = ATOM_SAMPLE_TABLE + ".stsz";
    private static final String ATOM_CHUNK_OFFSET = ATOM_SAMPLE_TABLE + ".stco";
    private static final String ATOM_CHUNK_OFFSET_64 = ATOM_SAMPLE_TABLE + ".co64";
    private static final int MAX_ATOM_LENGTH = 1024 * 1024;
    private static final int MAX_TITLE_SAMPLE_LENGTH = 64 * 1024;
    private static final int TEXT_LENGTH_PREFIX = 2;
    private static final byte[] BOM_UTF_16_BE = {(byte) 0xfe, (byte) 0xff};
    private static final byte[] BOM_UTF_16_LE = {(byte) 0xff, (byte) 0xfe};

    private final List<Chapter> chapters = new ArrayList<>();
    private final List<M4ATrack> tracks = new ArrayList<>();
    private M4ATrack currentTrack = null;

    public M4AChapterReader(InputStream input) {
        super(input, ATOM_NERO_CHAPTERS, ATOM_TRACK_HEADER, ATOM_CHAPTER_REFERENCE, ATOM_MEDIA_HEADER,
                ATOM_HANDLER, ATOM_TIME_TO_SAMPLE, ATOM_SAMPLE_TO_CHUNK, ATOM_SAMPLE_SIZE,
                ATOM_CHUNK_OFFSET, ATOM_CHUNK_OFFSET_64);
    }

    /**
     * Read the input stream populating the chapters list
     */
    public void readInputStream() {
        try {
            readAtoms();
            if (chapters.isEmpty()) {
                readQuickTimeChapters();
            }
        } catch (Exception e) {
            Log.d(TAG, "ERROR: " + e.getMessage());
        }
    }

    @Override
    protected boolean isRepeatable(String path) {
        return ATOM_TRACK.equals(path);
    }

    @Override
    protected void onAtom(String path, long chunkSize) throws IOException {
        if (!ATOM_NERO_CHAPTERS.equals(path)) {
            onTrackAtom(path, chunkSize);
            return;
        }
        Log.d(TAG, "Nero Chapter Atom found. Data Size: " + chunkSize);
        ByteBuffer byteBuffer = ByteBuffer.allocate((int) chunkSize).order(ByteOrder.BIG_ENDIAN);
        readFully(byteBuffer.array());
        // Skip the 5-byte header
        // Nero Chapter Atom consists of a 5-byte header followed by chapter data
        // The first 4 bytes are the version and flags, the 5th byte is reserved
        byteBuffer.position(5);
        // Get the chapter count
        int chapterCount = byteBuffer.getInt();
        Log.d(TAG, "Nero Chapter Count: " + chapterCount);

        // Parse each chapter
        for (int i = 0; i < chapterCount; i++) {
            long startTime = byteBuffer.getLong();
            int chapterNameSize = byteBuffer.get();
            byte[] chapterNameBytes = new byte[chapterNameSize];
            byteBuffer.get(chapterNameBytes, 0, chapterNameSize);
            String chapterName = new String(chapterNameBytes, StandardCharsets.UTF_8);

            Chapter chapter = new Chapter();
            chapter.setStart(startTime / 10000);
            chapter.setTitle(chapterName);
            chapter.setChapterId(String.valueOf(i + 1));
            chapters.add(chapter);

            Log.d(TAG, "Nero Chapter " + (i + 1) + ": " + chapter);
        }
    }

    private void onTrackAtom(String path, long payloadLength) throws IOException {
        if (ATOM_TRACK_HEADER.equals(path)) {
            startTrackAtHeader();
        }
        String type = path.substring(path.lastIndexOf('.') + 1);
        if (currentTrack == null || payloadLength > MAX_ATOM_LENGTH || !currentTrack.needsAtom(type)) {
            return;
        }
        ByteBuffer buffer = ByteBuffer.allocate((int) payloadLength).order(ByteOrder.BIG_ENDIAN);
        readFully(buffer.array());
        currentTrack.parseAtom(type, buffer);
    }

    private void startTrackAtHeader() {
        currentTrack = new M4ATrack();
        tracks.add(currentTrack);
    }

    private M4ATrack findChapterTrack() {
        for (M4ATrack track : tracks) {
            for (int chapterTrackId : track.getChapterTrackIds()) {
                for (M4ATrack candidate : tracks) {
                    if (candidate.getId() == chapterTrackId && candidate.isUsableChapterTrack()) {
                        return candidate;
                    }
                }
            }
        }
        return null;
    }

    private void readQuickTimeChapters() {
        M4ATrack chapterTrack = findChapterTrack();
        if (chapterTrack == null) {
            return;
        }
        long[] startTimes = chapterTrack.getSampleStartTimes();
        long[] offsets = chapterTrack.getSampleOffsets();
        boolean canReadTitles = true;
        for (int i = 0; i < startTimes.length; i++) {
            String title = null;
            if (canReadTitles) {
                try {
                    title = readTitle(offsets[i], chapterTrack.getSampleSize(i));
                } catch (IOException e) {
                    Log.d(TAG, "Unable to read chapter title: " + e.getMessage());
                    canReadTitles = false;
                }
            }
            Chapter chapter = new Chapter();
            chapter.setStart(startTimes[i]);
            chapter.setTitle(title);
            chapter.setChapterId(String.valueOf(i + 1));
            chapters.add(chapter);
            Log.d(TAG, "QuickTime Chapter " + (i + 1) + ": " + chapter);
        }
    }

    private String readTitle(long offset, int sampleLength) throws IOException {
        boolean isAlreadyPassed = offset == M4ATrack.NO_OFFSET || offset < getPosition();
        if (isAlreadyPassed || sampleLength <= TEXT_LENGTH_PREFIX || sampleLength > MAX_TITLE_SAMPLE_LENGTH) {
            return null;
        }
        skipBytes(offset - getPosition());
        byte[] sample = new byte[sampleLength];
        readFully(sample);
        return parseTitle(sample);
    }

    private static String parseTitle(byte[] sample) {
        ByteBuffer buffer = ByteBuffer.wrap(sample);
        int length = Math.min(Short.toUnsignedInt(buffer.getShort()), sample.length - TEXT_LENGTH_PREFIX);
        if (length <= 0) {
            return null;
        }
        int start = TEXT_LENGTH_PREFIX;
        Charset charset = StandardCharsets.UTF_8;
        if (startsWith(sample, start, length, BOM_UTF_16_BE)) {
            charset = StandardCharsets.UTF_16BE;
        } else if (startsWith(sample, start, length, BOM_UTF_16_LE)) {
            charset = StandardCharsets.UTF_16LE;
        }
        if (charset != StandardCharsets.UTF_8) {
            start += BOM_UTF_16_BE.length;
            length -= BOM_UTF_16_BE.length;
        }
        return new String(sample, start, length, charset);
    }

    private static boolean startsWith(byte[] data, int start, int length, byte[] prefix) {
        if (length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[start + i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    public List<Chapter> getChapters() {
        return chapters;
    }
}
