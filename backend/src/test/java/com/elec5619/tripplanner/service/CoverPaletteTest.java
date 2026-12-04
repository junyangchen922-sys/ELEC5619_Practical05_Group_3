package com.elec5619.tripplanner.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class CoverPaletteTest {
    private byte[] image(Consumer<Graphics2D> paint) throws Exception {
        var image = new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        paint.accept(graphics);
        graphics.dispose();
        var out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private byte[] image(Color color) throws Exception {
        return image(g -> { g.setColor(color); g.fillRect(0, 0, 100, 100); });
    }

    private double luminance(String hex) {
        Color color = Color.decode(hex);
        double[] channels = { color.getRed() / 255.0, color.getGreen() / 255.0, color.getBlue() / 255.0 };
        double[] weights = { .2126, .7152, .0722 };
        double result = 0;
        for (int i = 0; i < channels.length; i++) {
            double linear = channels[i] <= .04045 ? channels[i] / 12.92 : Math.pow((channels[i] + .055) / 1.055, 2.4);
            result += weights[i] * linear;
        }
        return result;
    }

    private double contrast(String first, String second) {
        double a = luminance(first), b = luminance(second);
        return (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
    }

    @Test
    void textSecondaryLabelsAndButtonsRemainReadableAcrossTheSpectrum() throws Exception {
        for (var color : new Color[] { Color.RED, Color.BLUE, Color.GREEN, Color.CYAN, Color.MAGENTA,
                Color.YELLOW, Color.WHITE, Color.BLACK, Color.GRAY, new Color(160, 130, 80),
                new Color(10, 30, 20), new Color(220, 230, 250) }) {
            var palette = CoverPalette.from(image(color));
            assertThat(palette.bg()).matches("#[a-f0-9]{6}");
            assertThat(contrast("#f3efdf", palette.bg())).isGreaterThanOrEqualTo(7.0);
            assertThat(contrast(palette.soft(), palette.bg())).isGreaterThanOrEqualTo(4.5);
            assertThat(contrast(palette.soft(), palette.deep())).isGreaterThanOrEqualTo(4.5);
            assertThat(contrast(palette.accent(), palette.deep())).isGreaterThanOrEqualTo(4.5);
            assertThat(luminance(palette.deep())).isLessThan(luminance(palette.bg()));
        }
    }

    @Test
    void themeHueAndLightnessFollowThePhotograph() throws Exception {
        var red = CoverPalette.from(image(Color.RED));
        var green = CoverPalette.from(image(Color.GREEN));
        var blue = CoverPalette.from(image(Color.BLUE));
        assertThat(Color.decode(red.bg()).getRed()).isGreaterThan(Color.decode(red.bg()).getBlue());
        assertThat(Color.decode(green.bg()).getGreen()).isGreaterThan(Color.decode(green.bg()).getRed());
        assertThat(Color.decode(blue.bg()).getBlue()).isGreaterThan(Color.decode(blue.bg()).getRed());
        assertThat(CoverPalette.from(image(new Color(150, 90, 50))).bg())
                .isNotEqualTo(CoverPalette.from(image(new Color(230, 160, 110))).bg());
    }

    @Test
    void monochromePhotosStayNeutralIncludingAllBlackAndAllWhite() throws Exception {
        for (var color : new Color[] { Color.BLACK, Color.GRAY, Color.WHITE }) {
            var palette = CoverPalette.from(image(color));
            for (String hex : new String[] { palette.dominant(), palette.bg(), palette.deep(), palette.soft(), palette.accent() }) {
                Color actual = Color.decode(hex);
                assertThat(actual.getRed()).isEqualTo(actual.getGreen()).isEqualTo(actual.getBlue());
            }
        }
    }

    @Test
    void neutralShadowsAndHighlightsDoNotDrownOutTheSubject() throws Exception {
        byte[] photo = image(g -> {
            g.setColor(new Color(12, 12, 12)); g.fillRect(0, 0, 100, 100);
            g.setColor(new Color(246, 246, 246)); g.fillRect(0, 0, 100, 45);
            g.setColor(new Color(100, 145, 40)); g.fillRect(20, 45, 60, 25);
        });
        Color selected = Color.decode(CoverPalette.from(photo).dominant());
        assertThat(selected.getGreen()).isGreaterThan(selected.getRed());
        assertThat(selected.getGreen()).isGreaterThan(selected.getBlue() * 2);
    }

    @Test
    void tinyBrightLogoDoesNotReplaceThePhotographPalette() throws Exception {
        byte[] photo = image(g -> {
            g.setColor(Color.GRAY); g.fillRect(0, 0, 100, 100);
            g.setColor(Color.RED); g.fillRect(0, 0, 10, 10);
        });
        Color selected = Color.decode(CoverPalette.from(photo).dominant());
        assertThat(Math.abs(selected.getRed() - selected.getGreen())).isLessThan(10);
        assertThat(Math.abs(selected.getRed() - selected.getBlue())).isLessThan(10);
    }

    @Test
    void nearbyRedHuesCombineAcrossTheHueCircleBoundary() throws Exception {
        byte[] photo = image(g -> {
            g.setColor(new Color(200, 40, 65)); g.fillRect(0, 0, 50, 100);
            g.setColor(new Color(200, 65, 40)); g.fillRect(50, 0, 50, 100);
        });
        Color selected = Color.decode(CoverPalette.from(photo).dominant());
        assertThat(selected.getRed()).isGreaterThan(selected.getGreen() * 2);
        assertThat(selected.getRed()).isGreaterThan(selected.getBlue() * 2);
        assertThat(CoverPalette.from(photo)).isEqualTo(CoverPalette.from(photo));
    }

    @Test
    void manualBackgroundStaysExactAndCompanionColoursAreReadable() {
        for (String chosen : new String[] { "#51443C", "#263d35", "#263746", "#4d3b48", "#292e31", "#173d43", "#000000" }) {
            CoverPalette palette = CoverPalette.fromBackground(chosen);
            assertThat(palette.bg()).isEqualTo(chosen.toLowerCase(java.util.Locale.ROOT));
            assertThat(palette.dominant()).isEqualTo(palette.bg());
            assertThat(contrast("#f3efdf", palette.bg())).isGreaterThanOrEqualTo(4.5);
            assertThat(contrast(palette.soft(), palette.bg())).isGreaterThanOrEqualTo(4.5);
            assertThat(contrast(palette.accent(), palette.deep())).isGreaterThanOrEqualTo(4.5);
        }
        assertThat(CoverPalette.fromBackground("#51443c"))
                .isEqualTo(new CoverPalette("#51443c", "#51443c", "#3a322d", "#cbc6c3", "#e0dad7"));
    }

    @Test
    void manualModeRejectsMalformedAndUnreadablyLightBackgrounds() {
        for (String chosen : new String[] { null, "", "red", "#abc", "#00000000", "#gggggg", "#ffffff", "#abcdef" }) {
            assertThatThrownBy(() -> CoverPalette.fromBackground(chosen)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> CoverPalette.fromBackground("#ffffff"))
                .hasMessageContaining("darker background");
    }

    @Test
    void invalidImageDataProducesAUsefulFailure() {
        assertThatThrownBy(() -> CoverPalette.from(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CoverPalette.from(new byte[0])).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CoverPalette.from(new byte[] { 1, 2, 3 })).isInstanceOf(IllegalArgumentException.class);
    }
}
