package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.exception.InvalidTripException;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class ActivityPhotoCodecTest {
    @Test void rejectsMalformedAndOversizedInput() {
        assertThat(ActivityPhotoCodec.decode(null)).isNull();
        for (String input : new String[]{"", "not base64!", "a".repeat(2796205)}) {
            assertThatThrownBy(() -> ActivityPhotoCodec.decode(input)).isInstanceOf(InvalidTripException.class);
        }
    }
    @Test void rejectsLargePixelDimensionsBeforeDecoding() throws Exception {
        var image = new java.awt.image.BufferedImage(5000, 4100, java.awt.image.BufferedImage.TYPE_BYTE_BINARY);
        var output = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", output);
        String encoded = java.util.Base64.getEncoder().encodeToString(output.toByteArray());
        assertThatThrownBy(() -> ActivityPhotoCodec.decode(encoded)).isInstanceOf(InvalidTripException.class);
    }
}
