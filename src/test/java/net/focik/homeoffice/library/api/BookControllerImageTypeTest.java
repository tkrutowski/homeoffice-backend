package net.focik.homeoffice.library.api;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BookControllerImageTypeTest {

    private static byte[] bytes(int... values) {
        byte[] b = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            b[i] = (byte) values[i];
        }
        return b;
    }

    @Test
    void recognizesSupportedFormatsBySignature() {
        assertEquals("image/jpeg", BookController.detectImageType(bytes(0xFF, 0xD8, 0xFF, 0xE0, 0x00)));
        assertEquals("image/png", BookController.detectImageType(bytes(0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0)));
        assertEquals("image/gif", BookController.detectImageType("GIF89a...".getBytes(StandardCharsets.US_ASCII)));
        assertEquals("image/webp", BookController.detectImageType("RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void rejectsUnsupportedOrTooShortContent() {
        // HEIC (iPhone): ....ftypheic
        assertNull(BookController.detectImageType(bytes(0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'h', 'e', 'i', 'c')));
        assertNull(BookController.detectImageType("%PDF-1.7".getBytes(StandardCharsets.US_ASCII)));
        assertNull(BookController.detectImageType(bytes(0xFF, 0xD8)));
        assertNull(BookController.detectImageType(new byte[0]));
    }
}
