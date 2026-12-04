package com.elec5619.tripplanner.account;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import static org.junit.jupiter.api.Assertions.*;

class AvatarCodecTest {
    @Test void bytesAndBase64ProduceTheSameBoundedJpeg() throws Exception {
        var input = new BufferedImage(800, 400, BufferedImage.TYPE_INT_ARGB);
        var png = new ByteArrayOutputStream();
        ImageIO.write(input, "png", png);
        byte[] bytes = png.toByteArray();
        byte[] cleaned = AvatarCodec.decodeBytes(bytes);
        assertArrayEquals(AvatarCodec.decode(Base64.getEncoder().encodeToString(bytes)), cleaned);
        assertEquals(0xff, cleaned[0] & 0xff);
        assertEquals(0xd8, cleaned[1] & 0xff);
        var image = ImageIO.read(new ByteArrayInputStream(cleaned));
        assertEquals(384, image.getWidth());
        assertEquals(192, image.getHeight());
    }

    @Test void directBytesRejectNullEmptyOversizedAndNonImages() {
        for (byte[] bytes : new byte[][] {null, new byte[0], new byte[2 * 1024 * 1024 + 1], {1, 2, 3}}) {
            var error = assertThrows(ResponseStatusException.class, () -> AvatarCodec.decodeBytes(bytes));
            assertEquals(400, error.getStatusCode().value());
        }
    }

    @Test void base64WrapperRetainsItsNullAndMalformedInputContract() {
        assertNull(AvatarCodec.decode(null));
        assertThrows(ResponseStatusException.class, () -> AvatarCodec.decode("not-base64!"));
        assertThrows(ResponseStatusException.class, () -> AvatarCodec.decode(""));
    }
}
