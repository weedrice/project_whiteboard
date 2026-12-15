package com.weedrice.whiteboard.domain.file.service;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.zip.CRC32;

import static java.nio.ByteOrder.BIG_ENDIAN;
import static java.nio.ByteOrder.LITTLE_ENDIAN;
import static java.nio.charset.StandardCharsets.ISO_8859_1;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class ImageMetadataSanitizerTest {

    @Test
    void jpegRetainsOnlyOrientationFromExifAndPreservesScanBytes() throws IOException {
        byte[] original = geotaggedJpeg();
        int scan = new String(original, ISO_8859_1).indexOf("\u00ff\u00da");
        byte[] expectedScan = Arrays.copyOfRange(original, scan, original.length);

        byte[] cleaned = ImageMetadataSanitizer.sanitize(join(original, bytes("trailing-location-private")));

        assertThat(cleaned).endsWith(expectedScan);
        assertThat(ImageIO.read(new ByteArrayInputStream(cleaned)).getWidth()).isEqualTo(3);
        String binary = new String(cleaned, ISO_8859_1);
        assertThat(binary).doesNotContain("location-private", "Photoshop 3.0", "http://ns.adobe.com/");
        int exif = binary.indexOf("Exif\0\0");
        assertThat(exif).isPositive();
        assertThat(ByteBuffer.wrap(cleaned).getShort(exif - 2)).isEqualTo((short) 34);
        ByteBuffer tiff = ByteBuffer.wrap(cleaned, exif + 6, 26).slice();
        tiff.order(tiff.get(0) == 'I' ? LITTLE_ENDIAN : BIG_ENDIAN);
        assertThat(tiff.getInt(4)).isEqualTo(8);
        assertThat(tiff.getShort(8)).isEqualTo((short) 1);
        assertThat(tiff.getShort(10)).isEqualTo((short) 0x0112);
        assertThat(tiff.getShort(12)).isEqualTo((short) 3);
        assertThat(tiff.getInt(14)).isEqualTo(1);
        assertThat(tiff.getShort(18)).isEqualTo((short) 6);
        assertThat(tiff.getInt(22)).isZero();
    }

    @Test
    void pngRemovesExifAndInternationalTextWithoutChangingImageChunks() {
        byte[] plain = image("png");
        int afterHeader = 8 + 12 + 13;
        byte[] tagged = join(Arrays.copyOf(plain, afterHeader), pngChunk("eXIf", gpsTiff(false)),
                pngChunk("iTXt", bytes("Description\0\0\0\0\0location-private")),
                Arrays.copyOfRange(plain, afterHeader, plain.length));

        assertThat(ImageMetadataSanitizer.sanitize(tagged)).containsExactly(plain);
    }

    @Test
    void webpRemovesExifAndPaddedXmpAndUpdatesFlagsAndRiffLengthWhileKeepingAlpha() {
        // One transparent lossless pixel in a VP8X container.
        byte[] plain = join(bytes("RIFF"), hex("2c000000"), bytes("WEBPVP8X"),
                hex("0a00000010000000000000000000"), bytes("VP8L"), hex("0d0000002f00000010071011118888fe0700"));
        byte[] tiff = gpsTiff(false);
        byte[] tagged = join(plain, bytes("EXIF"), ByteBuffer.allocate(4).order(LITTLE_ENDIAN).putInt(tiff.length).array(),
                tiff, bytes("XMP "), hex("13000000"), bytes("<location-private/>\0"));
        ByteBuffer.wrap(tagged).order(LITTLE_ENDIAN).putInt(4, tagged.length - 8);
        tagged[20] |= 0x0c;

        assertThat(ImageMetadataSanitizer.sanitize(tagged)).containsExactly(plain);
    }

    @Test
    void animatedGifDropsApplicationMetadataAndCommentsButKeepsLoopDelaysAndFrames() {
        byte[] header = join(bytes("GIF89a"), hex("01000100800000000000ffffff21ff0b"),
                bytes("NETSCAPE2.0"), hex("0301000000"));
        byte[] first = hex("21f904000a0000002c0000000001000100000202440100");
        byte[] last = hex("21f90400140000002c00000000010001000002024c01003b");
        byte[] tagged = join(header, hex("21ff0b"), bytes("XMP DataXMP"), hex("10"),
                bytes("location-private\0"), first, hex("21fe10"), bytes("location-private\0"), last);

        assertThat(ImageMetadataSanitizer.sanitize(tagged)).containsExactly(join(header, first, last));
    }

    @Test
    void rejectsTruncatedSegmentsChunksAndSubBlocks() {
        for (byte[] truncated : new byte[][]{
                hex("ffd8ffe1002045786966"),
                hex("89504e470d0a1a0a0000000d4948445200"),
                join(bytes("RIFF"), hex("0e000000"), bytes("WEBPEXIF"), hex("200000000000")),
                join(bytes("GIF89a"), hex("0100010000000021fe1000"))
        }) {
            assertThatIllegalArgumentException().isThrownBy(() -> ImageMetadataSanitizer.sanitize(truncated));
        }
    }

    static byte[] geotaggedJpeg() {
        byte[] jpeg = image("jpeg");
        int afterJfif = 4 + Short.toUnsignedInt(ByteBuffer.wrap(jpeg).getShort(4));
        return join(Arrays.copyOf(jpeg, afterJfif),
                jpegSegment(0xe1, join(bytes("Exif\0\0"), gpsTiff(true))),
                jpegSegment(0xe1, bytes("http://ns.adobe.com/xap/1.0/\0<location-private/>")),
                jpegSegment(0xed, join(bytes("Photoshop 3.0\0"), bytes("8BIM"), hex("04040000000000151c02780010"),
                        bytes("location-private\0"))),
                Arrays.copyOfRange(jpeg, afterJfif, jpeg.length));
    }

    private static byte[] gpsTiff(boolean withOrientation) {
        // Little-endian IFD0 points to a GPS IFD with version, refs and two rational triplets.
        int gpsOffset = withOrientation ? 38 : 26;
        int latitudeOffset = gpsOffset + 2 + 5 * 12 + 4;
        ByteBuffer tiff = ByteBuffer.allocate(latitudeOffset + 48).order(LITTLE_ENDIAN);
        tiff.put(hex("49492a0008000000")).putShort((short) (withOrientation ? 2 : 1));
        if (withOrientation) {
            tiff.put(hex("120103000100000006000000"));
        }
        tiff.put(hex("2588040001000000")).putInt(gpsOffset).putInt(0);
        tiff.putShort((short) 5).put(hex("000001000400000002030000"));
        tiff.put(hex("01000200020000004e0000000200050003000000")).putInt(latitudeOffset);
        tiff.put(hex("0300020002000000450000000400050003000000")).putInt(latitudeOffset + 24).putInt(0);
        for (int coordinate : new int[]{1, 2, 3, 4, 5, 6}) {
            tiff.putInt(coordinate).putInt(1);
        }
        return tiff.array();
    }

    private static byte[] jpegSegment(int marker, byte[] data) {
        return ByteBuffer.allocate(4 + data.length).put((byte) 0xff).put((byte) marker)
                .putShort((short) (data.length + 2)).put(data).array();
    }

    private static byte[] pngChunk(String name, byte[] data) {
        byte[] payload = join(bytes(name), data);
        CRC32 crc = new CRC32();
        crc.update(payload);
        return ByteBuffer.allocate(payload.length + 8).putInt(data.length).put(payload).putInt((int) crc.getValue()).array();
    }

    private static byte[] image(String format) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ImageIO.write(new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB), format, output);
            return output.toByteArray();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            output.writeBytes(part);
        }
        return output.toByteArray();
    }

    private static byte[] bytes(String value) {
        return value.getBytes(ISO_8859_1);
    }

    private static byte[] hex(String value) {
        return HexFormat.of().parseHex(value);
    }
}
