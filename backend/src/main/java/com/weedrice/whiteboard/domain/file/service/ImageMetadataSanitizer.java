package com.weedrice.whiteboard.domain.file.service;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;

/**
 * Removes location-bearing metadata without decoding pixels, changing compression or flattening animation.
 * The caller owns the bounded input array. Every rewrite fits in the source segment, so output can be
 * compacted in place. Reject broken framing rather than falling back to the unfiltered input.
 */
final class ImageMetadataSanitizer {
    private static final byte[] EXIF = {'E', 'x', 'i', 'f', 0, 0};
    private static final byte[] PNG = {(byte) 137, 'P', 'N', 'G', 13, 10, 26, 10};
    private static final int TIFF_SIZE = 26;
    private final byte[] data;
    private final ByteBuffer output;
    private int orientation;

    private ImageMetadataSanitizer(byte[] data) {
        this.data = data;
        this.output = ByteBuffer.wrap(data);
    }

    static byte[] sanitize(byte[] data) {
        return sanitizeWithOrientation(data).bytes();
    }

    record CleanImage(byte[] bytes, int orientation) {}

    static CleanImage sanitizeWithOrientation(byte[] data) {
        ImageMetadataSanitizer filter = new ImageMetadataSanitizer(data);
        filter.clean();
        int length = filter.output.position();
        return new CleanImage(length == data.length ? data : Arrays.copyOf(data, length), filter.orientation);
    }

    private void clean() {
        if (matches(0, PNG)) {
            png();
        } else if (matches(0, "RIFF") && matches(8, "WEBP")) {
            webp();
        } else if (matches(0, "GIF89a") || matches(0, "GIF87a")) {
            gif();
        } else {
            require(u8(0) == 0xff && u8(1) == 0xd8);
            jpeg();
        }
    }

    private void jpeg() {
        keep(0, 2);
        int pos = 2;
        while (pos < data.length) {
            int start = pos;
            require(u8(pos) == 0xff);
            while (u8(pos) == 0xff) pos++;
            int marker = u8(pos++);
            if (marker == 0xd9) {
                keep(start, pos);
                return; // Do not expose trailing data such as a motion photo or a second image.
            }
            if (marker == 1 || (marker >= 0xd0 && marker <= 0xd7)) {
                keep(start, pos);
                continue;
            }
            int size = (u8(pos) << 8) | u8(pos + 1);
            require(size >= 2 && size <= data.length - pos);
            int end = pos + size;
            if (marker == 0xe1 && size >= 8 && matches(pos + 2, EXIF)) {
                if (readOrientation(pos + 8, end)) {
                    output.putShort((short) 0xffe1).putShort((short) (8 + TIFF_SIZE)).put(EXIF);
                    writeOrientation();
                }
            } else if (marker != 0xfe && (marker < 0xe0 || marker > 0xef
                    || marker == 0xe0 || marker == 0xee
                    || (marker == 0xe2 && size >= 14 && matches(pos + 2, "ICC_PROFILE\0")))) {
                // Keep image framing, JFIF, Adobe colour transform and ICC, drop XMP/IPTC/comments.
                keep(start, end);
            }
            pos = end;
            if (marker == 0xda) {
                // Entropy-coded scans can contain stuffed FF bytes and restart markers. Progressive
                // images can also have further metadata between scans.
                while (pos < data.length) {
                    if (u8(pos) != 0xff) {
                        pos++;
                        continue;
                    }
                    int next = u8(pos + 1);
                    if (next != 0 && (next < 0xd0 || next > 0xd7)) break;
                    pos += 2;
                }
                keep(end, pos);
            }
        }
        throw invalid();
    }

    private void png() {
        keep(0, PNG.length);
        int pos = PNG.length;
        while (pos < data.length) {
            require(data.length - pos >= 12);
            int size = output.getInt(pos);
            require(size >= 0 && size <= data.length - pos - 12);
            int end = pos + 12 + size;
            String tag = tag(pos + 4);
            switch (tag) {
                case "tEXt", "iTXt", "zTXt", "tIME" -> { /* free text, XMP, creation data */ }
                case "eXIf" -> {
                    if (readOrientation(pos + 8, end - 4)) {
                        output.putInt(TIFF_SIZE);
                        int offset = output.position();
                        output.putInt(0x65584966); // eXIf
                        writeOrientation();
                        CRC32 crc = new CRC32();
                        crc.update(data, offset, 4 + TIFF_SIZE);
                        output.putInt((int) crc.getValue());
                    }
                }
                default -> keep(pos, end);
            }
            if ("IEND".equals(tag)) {
                require(size == 0);
                return;
            }
            pos = end;
        }
        throw invalid();
    }

    private void webp() {
        output.order(ByteOrder.LITTLE_ENDIAN);
        int size = output.getInt(4);
        require(size >= 4 && size <= data.length - 8);
        int limit = size + 8;
        keep(0, 12);
        int flags = -1;
        for (int pos = 12; pos < limit;) {
            require(limit - pos >= 8);
            int length = output.getInt(pos + 4);
            require(length >= 0 && length <= limit - pos - 8);
            int end = pos + 8 + length + (length & 1);
            require(end <= limit);
            switch (tag(pos)) {
                case "XMP " -> { /* remove */ }
                case "EXIF" -> {
                    int offset = pos + 8;
                    if (length >= EXIF.length && matches(offset, EXIF)) offset += EXIF.length;
                    if (readOrientation(offset, pos + 8 + length)) {
                        output.putInt(0x46495845).putInt(TIFF_SIZE); // EXIF
                        writeOrientation();
                    }
                }
                case "VP8X" -> {
                    require(flags < 0 && length == 10);
                    flags = output.position() + 8;
                    keep(pos, end);
                }
                default -> keep(pos, end);
            }
            pos = end;
        }
        if (flags >= 0) {
            data[flags] = (byte) ((data[flags] & ~0x0c) | (orientation != 0 ? 0x08 : 0));
        }
        output.putInt(4, output.position() - 8);
    }

    private void gif() {
        int pos = 13 + paletteSize(u8(10));
        keep(0, pos);
        while (pos < data.length) {
            int start = pos;
            int block = u8(pos++);
            if (block == 0x3b) {
                keep(start, pos);
                return;
            }
            boolean retain;
            if (block == 0x2c) {
                pos += 9 + paletteSize(u8(pos + 8)) + 1; // image descriptor, palette, LZW code size
                retain = true;
            } else {
                require(block == 0x21);
                int extension = u8(pos++);
                retain = extension == 0xf9 || extension == 0x01
                        || (extension == 0xff && u8(pos) == 11
                        && (matches(pos + 1, "NETSCAPE2.0") || matches(pos + 1, "ANIMEXTS1.0")));
            }
            int length;
            while ((length = u8(pos++)) != 0) pos += length;
            if (retain) keep(start, pos);
        }
        throw invalid();
    }

    private static int paletteSize(int packed) {
        return (packed & 0x80) == 0 ? 0 : 3 << ((packed & 7) + 1);
    }

    // Read only IFD0's inline SHORT orientation. Never follow GPS, thumbnail or nested IFD pointers.
    private boolean readOrientation(int start, int end) {
        if (orientation != 0 || end - start < TIFF_SIZE) return false;
        ByteBuffer tiff = ByteBuffer.wrap(data, start, end - start).slice();
        int order = tiff.getShort(0);
        if (order == 0x4949) tiff.order(ByteOrder.LITTLE_ENDIAN);
        else if (order != 0x4d4d) return false;
        if (tiff.getShort(2) != 42) return false;
        int ifd = tiff.getInt(4);
        if (ifd < 8 || ifd > tiff.limit() - 2) return false;
        int count = Short.toUnsignedInt(tiff.getShort(ifd));
        for (int i = 0, p = ifd + 2; i < count && p <= tiff.limit() - 12; i++, p += 12) {
            if (tiff.getShort(p) == 0x0112 && tiff.getShort(p + 2) == 3 && tiff.getInt(p + 4) == 1) {
                int value = tiff.getShort(p + 8);
                if (value < 1 || value > 8) return false;
                orientation = value;
                return true;
            }
        }
        return false;
    }

    private void writeOrientation() {
        ByteOrder previous = output.order();
        output.order(ByteOrder.BIG_ENDIAN).putInt(0x4d4d002a).putInt(8).putShort((short) 1)
                .putShort((short) 0x0112).putShort((short) 3).putInt(1)
                .putShort((short) orientation).putShort((short) 0).putInt(0).order(previous);
    }

    private void keep(int start, int end) {
        require(end <= data.length && output.position() <= start);
        if (start != output.position()) System.arraycopy(data, start, data, output.position(), end - start);
        output.position(output.position() + end - start);
    }

    private int u8(int pos) {
        require(pos < data.length);
        return data[pos] & 0xff;
    }

    private String tag(int pos) {
        return new String(data, pos, 4, StandardCharsets.ISO_8859_1);
    }

    private boolean matches(int pos, String value) {
        return matches(pos, value.getBytes(StandardCharsets.ISO_8859_1));
    }

    private boolean matches(int pos, byte[] value) {
        return pos <= data.length - value.length
                && Arrays.equals(data, pos, pos + value.length, value, 0, value.length);
    }

    private static void require(boolean valid) {
        if (!valid) throw invalid();
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid image structure");
    }
}
