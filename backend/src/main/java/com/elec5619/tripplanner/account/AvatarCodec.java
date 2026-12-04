package com.elec5619.tripplanner.account;

import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import javax.imageio.ImageIO;

/** Validate actual image bytes, bound decoding, strip metadata and store JPEG. */
public final class AvatarCodec {
    private AvatarCodec() {}

    public static byte[] decode(String base64) {
        if (base64 == null) return null;
        try {
            if (base64.isBlank() || base64.length() > 2796204) throw new IllegalArgumentException();
            return decodeBytes(Base64.getDecoder().decode(base64));
        } catch (IllegalArgumentException ex) {
            throw invalidImage();
        }
    }

    /** Multipart uploads already contain bytes; validate them without a Base64 round trip. */
    public static byte[] decodeBytes(byte[] bytes) {
        try {
            if (bytes == null || bytes.length == 0 || bytes.length > 2 * 1024 * 1024) {
                throw new IllegalArgumentException();
            }
            try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
                var readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) throw new IllegalArgumentException();
                var reader = readers.next();
                try {
                    String format = reader.getFormatName();
                    if (!format.equalsIgnoreCase("JPEG") && !format.equalsIgnoreCase("PNG")) {
                        throw new IllegalArgumentException();
                    }
                    reader.setInput(input);
                    int w = reader.getWidth(0), h = reader.getHeight(0);
                    if (w < 1 || h < 1 || (long) w * h > 20000000) throw new IllegalArgumentException();
                    BufferedImage source = reader.read(0);
                    double ratio = Math.min(1.0, 384.0 / Math.max(w, h));
                    BufferedImage output = new BufferedImage(Math.max(1, (int)(w * ratio)),
                            Math.max(1, (int)(h * ratio)), BufferedImage.TYPE_INT_RGB);
                    var graphics = output.createGraphics();
                    try {
                        graphics.setColor(Color.WHITE);
                        graphics.fillRect(0, 0, output.getWidth(), output.getHeight());
                        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                        graphics.drawImage(source, 0, 0, output.getWidth(), output.getHeight(), null);
                    } finally { graphics.dispose(); }
                    var result = new ByteArrayOutputStream();
                    ImageIO.write(output, "jpg", result);
                    if (result.size() > 2 * 1024 * 1024) throw new IllegalArgumentException();
                    return result.toByteArray();
                } finally { reader.dispose(); }
            }
        } catch (java.io.IOException | IllegalArgumentException ex) {
            throw invalidImage();
        }
    }
    private static ResponseStatusException invalidImage() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Choose a valid JPEG or PNG up to 2 MB and 20 megapixels");
    }
}
