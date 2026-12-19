package de.danoeh.antennapod.parser.media.m4a;

import de.danoeh.antennapod.model.feed.Chapter;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

@RunWith(RobolectricTestRunner.class)
public class M4AChapterReaderTest {

    @Test
    public void testFiles() throws IOException {
        testFile();
    }

    public void testFile() throws IOException {
        InputStream inputStream = getClass().getClassLoader()
                .getResource("nero-chapters.m4a").openStream();
        M4AChapterReader reader = new M4AChapterReader(inputStream);
        reader.readInputStream();
        List<Chapter> chapters = reader.getChapters();

        assertEquals(4, chapters.size());

        assertEquals(0, chapters.get(0).getStart());
        assertEquals(3000, chapters.get(1).getStart());
        assertEquals(6000, chapters.get(2).getStart());
        assertEquals(9000, chapters.get(3).getStart());

        assertEquals("Chapter 1 - ❤️😊", chapters.get(0).getTitle());
        assertEquals("Chapter 2 - ßöÄ", chapters.get(1).getTitle());
        assertEquals("Chapter 3 - 爱", chapters.get(2).getTitle());
        assertEquals("Chapter 4", chapters.get(3).getTitle());
    }

    @Test
    public void testQuickTimeChapterTrack() throws IOException {
        List<Chapter> chapters = readChapters("auphonic.m4a");

        assertEquals(4, chapters.size());

        assertEquals(0, chapters.get(0).getStart());
        assertEquals(3000, chapters.get(1).getStart());
        assertEquals(6000, chapters.get(2).getStart());
        assertEquals(9000, chapters.get(3).getStart());

        assertEquals("Chapter 1 - ❤️😊", chapters.get(0).getTitle());
        assertEquals("Chapter 2 - ßöÄ", chapters.get(1).getTitle());
        assertEquals("Chapter 3 - 爱", chapters.get(2).getTitle());
        assertEquals("Chapter 4", chapters.get(3).getTitle());
    }

    @Test
    public void testQuickTimeChapterTrackReferencedAfterMediaAtom() throws IOException {
        List<Chapter> chapters = readChapters("hindenburg-journalist-pro.m4a");

        assertEquals(2, chapters.size());
        assertEquals(0, chapters.get(0).getStart());
        assertEquals(5005, chapters.get(1).getStart());
        assertEquals("Chapter Marker 1", chapters.get(0).getTitle());
        assertEquals("Chapter Marker 2", chapters.get(1).getTitle());
    }

    @Test
    public void testNeroChaptersArePreferredOverQuickTimeChapterTrack() throws IOException {
        List<Chapter> chapters = readChapters("ffmpeg.m4a");

        assertEquals(4, chapters.size());
        assertEquals(0, chapters.get(0).getStart());
        assertEquals(9000, chapters.get(3).getStart());
        assertEquals("Chapter 1 – Ünïcödé ✨", chapters.get(0).getTitle());
    }

    @Test
    public void testQuickTimeChapterTrackBeforeMediaData() throws IOException {
        byte[] file = createFileWithChapterTrack(true, "First", "﻿Second – UTF-16");
        M4AChapterReader reader = new M4AChapterReader(new ByteArrayInputStream(file));
        reader.readInputStream();
        List<Chapter> chapters = reader.getChapters();

        assertEquals(2, chapters.size());
        assertEquals(0, chapters.get(0).getStart());
        assertEquals(1500, chapters.get(1).getStart());
        assertEquals("First", chapters.get(0).getTitle());
        assertEquals("Second – UTF-16", chapters.get(1).getTitle());
    }

    @Test
    public void testQuickTimeChapterTrackAfterMediaData() throws IOException {
        byte[] file = createFileWithChapterTrack(false, "First", "Second");
        M4AChapterReader reader = new M4AChapterReader(new ByteArrayInputStream(file));
        reader.readInputStream();
        List<Chapter> chapters = reader.getChapters();

        assertEquals(2, chapters.size());
        assertEquals(0, chapters.get(0).getStart());
        assertEquals(1500, chapters.get(1).getStart());
        assertNull(chapters.get(0).getTitle());
        assertNull(chapters.get(1).getTitle());
    }

    private List<Chapter> readChapters(String filename) throws IOException {
        InputStream inputStream = getClass().getClassLoader().getResource(filename).openStream();
        M4AChapterReader reader = new M4AChapterReader(inputStream);
        reader.readInputStream();
        return reader.getChapters();
    }

    private static byte[] createFileWithChapterTrack(boolean moovFirst, String... titles) throws IOException {
        ByteArrayOutputStream samples = new ByteArrayOutputStream();
        int[] sampleSizes = new int[titles.length];
        for (int i = 0; i < titles.length; i++) {
            byte[] text = titles[i].startsWith("﻿")
                    ? titles[i].getBytes(StandardCharsets.UTF_16BE) : titles[i].getBytes(StandardCharsets.UTF_8);
            samples.write(text.length >> 8);
            samples.write(text.length);
            samples.write(text);
            sampleSizes[i] = text.length + 2;
        }
        byte[] ftyp = atom("ftyp", ints(fourCc("M4A "), 0));
        byte[] mdat = atom("mdat", samples.toByteArray());
        int moovLength = createMoov(0, sampleSizes).length;
        long chunkOffset = (moovFirst ? ftyp.length + moovLength : ftyp.length) + 8;
        byte[] moov = createMoov(chunkOffset, sampleSizes);
        return moovFirst ? concat(ftyp, moov, mdat) : concat(ftyp, mdat, moov);
    }

    private static byte[] createMoov(long chunkOffset, int[] sampleSizes) throws IOException {
        int[] sampleSizeTable = new int[sampleSizes.length + 3];
        sampleSizeTable[2] = sampleSizes.length;
        System.arraycopy(sampleSizes, 0, sampleSizeTable, 3, sampleSizes.length);
        byte[] audioTrack = atom("trak", concat(
                atom("tkhd", ints(0, 0, 0, 1)),
                atom("tref", atom("chap", ints(2))),
                atom("mdia", concat(
                        atom("mdhd", ints(0, 0, 0, 44100, 0)),
                        atom("hdlr", ints(0, 0, fourCc("soun")))))));
        byte[] chapterTrack = atom("trak", concat(
                atom("tkhd", ints(0, 0, 0, 2)),
                atom("mdia", concat(
                        atom("mdhd", ints(0, 0, 0, 1000, 0)),
                        atom("hdlr", ints(0, 0, fourCc("text"))),
                        atom("minf", atom("stbl", concat(
                                atom("stts", ints(0, 1, sampleSizes.length, 1500)),
                                atom("stsc", ints(0, 1, 1, sampleSizes.length, 1)),
                                atom("stsz", ints(sampleSizeTable)),
                                atom("stco", ints(0, 1, (int) chunkOffset)))))))));
        return atom("moov", concat(atom("mvhd", ints(0)), audioTrack, chapterTrack));
    }

    private static byte[] atom(String type, byte[] payload) {
        return ByteBuffer.allocate(8 + payload.length).putInt(8 + payload.length)
                .put(type.getBytes(StandardCharsets.ISO_8859_1)).put(payload).array();
    }

    private static int fourCc(String type) {
        return ByteBuffer.wrap(type.getBytes(StandardCharsets.ISO_8859_1)).getInt();
    }

    private static byte[] ints(int... values) {
        ByteBuffer buffer = ByteBuffer.allocate(values.length * 4);
        for (int value : values) {
            buffer.putInt(value);
        }
        return buffer.array();
    }

    private static byte[] concat(byte[]... parts) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            output.write(part);
        }
        return output.toByteArray();
    }
}
