package com.elec5619.tripplanner.service;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/** Image-derived hue families, with measured contrast for the dark trip interface. */
public record CoverPalette(String dominant, String bg, String deep, String soft, String accent) {
    public static final int VERSION = 2;
    private static final Color TEXT = Color.decode("#f3efdf");
    private static final int HUE_CANDIDATES = 24;
    private static final double HUE_RADIUS = 1.0 / 12.0;

    public static CoverPalette from(byte[] imageBytes) {
        if (imageBytes == null || imageBytes.length == 0) {
            throw new IllegalArgumentException("Unreadable cover");
        }
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(imageBytes));
            if (image == null) throw new IllegalArgumentException("Unreadable cover");
            Color base = representativeColor(image);
            double[] hsl = toHsl(base);
            // Preserve a monochrome photograph instead of inventing a coloured theme.
            double saturation = hsl[1] < .08 ? hsl[1] : clamp(hsl[1] * .82, .22, .58);
            double lightness = .23 + .15 * hsl[2];
            Color background = hsl(hsl[0], saturation, lightness);
            while (contrast(TEXT, background) < 7.0 && lightness > .12) {
                lightness -= .005;
                background = hsl(hsl[0], saturation, lightness);
            }
            Color sidebar = hsl(hsl[0], saturation * .85, lightness * .73);
            Color secondary = readableTint(hsl[0], saturation * .45, .73 + .07 * hsl[2], background);
            Color highlight = readableTint(hsl[0], saturation * .9, .84 + .04 * hsl[2], background);
            return new CoverPalette(hex(base), hex(background), hex(sidebar), hex(secondary), hex(highlight));
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not read cover colors", ex);
        }
    }

    /** Keep the selected background exactly; derive readable companion colours. */
    public static CoverPalette fromBackground(String background) {
        if (background == null || !background.matches("#[0-9a-fA-F]{6}")) {
            throw new IllegalArgumentException("Choose a background in #RRGGBB format.");
        }
        Color base = Color.decode(background);
        if (contrast(TEXT, base) < 4.5) {
            throw new IllegalArgumentException("Choose a darker background so the page text stays readable.");
        }
        double[] tone = toHsl(base);
        Color sidebar = hsl(tone[0], tone[1] * .85, tone[2] * .73);
        double tintSaturation = Math.min(tone[1], .58);
        Color secondary = readableTint(tone[0], tintSaturation * .45, .78, base);
        Color highlight = readableTint(tone[0], tintSaturation * .9, .86, base);
        return new CoverPalette(hex(base), hex(base), hex(sidebar), hex(secondary), hex(highlight));
    }

    private static Color representativeColor(BufferedImage image) {
        List<Sample> samples = new ArrayList<>();
        double[] scores = new double[HUE_CANDIDATES];
        double[] areas = new double[HUE_CANDIDATES];
        double[] neutral = new double[4];
        double totalWeight = 0;
        // Sampling cost is bounded for large uploaded covers.
        int step = Math.max(1, (int) Math.ceil(Math.max(image.getWidth(), image.getHeight()) / 128.0));
        for (int y = 0; y < image.getHeight(); y += step) {
            for (int x = 0; x < image.getWidth(); x += step) {
                Color color = new Color(image.getRGB(x, y), true);
                double alpha = color.getAlpha() / 255.0;
                if (alpha == 0) continue;
                double[] tone = toHsl(color);
                double max = Math.max(color.getRed(), Math.max(color.getGreen(), color.getBlue())) / 255.0;
                double min = Math.min(color.getRed(), Math.min(color.getGreen(), color.getBlue())) / 255.0;
                double exposure = Math.max(.02, 1 - Math.pow((tone[2] - .5) / .5, 2));
                double nx = Math.abs(2.0 * x / Math.max(1, image.getWidth() - 1) - 1);
                double ny = Math.abs(2.0 * y / Math.max(1, image.getHeight() - 1) - 1);
                double weight = alpha * exposure * (.7 + .6 * (1 - nx) * (1 - ny));
                totalWeight += weight;
                accumulate(neutral, color, weight);
                // Chroma and exposure suppress neutral buildings, deep shade and pale sky;
                // texture discounts large flat backdrops; the area requirement below
                // stops a tiny colourful logo taking over.
                if (tone[1] < .12 || max - min < .04) continue;
                double visibleSaturation = (max - min) / max;
                double detail = detailAt(image, x, y, step, color);
                double prominence = weight * Math.pow(visibleSaturation, 1.3) * Math.sqrt(max - min)
                        * (.3 + .7 * detail);
                samples.add(new Sample(color, tone[0], prominence));
                for (int candidate = 0; candidate < HUE_CANDIDATES; candidate++) {
                    double distance = hueDistance(tone[0], candidate / (double) HUE_CANDIDATES);
                    if (distance < HUE_RADIUS) {
                        double affinity = 1 - distance / HUE_RADIUS;
                        scores[candidate] += prominence * affinity;
                        areas[candidate] += weight;
                    }
                }
            }
        }
        if (totalWeight == 0) throw new IllegalArgumentException("Cover has no visible pixels");
        int best = -1;
        for (int candidate = 0; candidate < HUE_CANDIDATES; candidate++) {
            if (areas[candidate] >= totalWeight * .08 && (best < 0 || scores[candidate] > scores[best])) {
                best = candidate;
            }
        }
        if (best < 0) return average(neutral);
        double[] chosen = new double[4];
        double hue = best / (double) HUE_CANDIDATES;
        for (Sample sample : samples) {
            double affinity = 1 - hueDistance(sample.hue(), hue) / HUE_RADIUS;
            if (affinity > 0) accumulate(chosen, sample.color(), sample.prominence() * affinity);
        }
        return chosen[3] == 0 ? average(neutral) : average(chosen);
    }

    private record Sample(Color color, double hue, double prominence) {}

    private static double detailAt(BufferedImage image, int x, int y, int step, Color color) {
        Color right = new Color(image.getRGB(Math.min(image.getWidth() - 1, x + step), y));
        Color below = new Color(image.getRGB(x, Math.min(image.getHeight() - 1, y + step)));
        double variation = (Math.abs(color.getRed() - right.getRed()) + Math.abs(color.getGreen() - right.getGreen())
                + Math.abs(color.getBlue() - right.getBlue()) + Math.abs(color.getRed() - below.getRed())
                + Math.abs(color.getGreen() - below.getGreen()) + Math.abs(color.getBlue() - below.getBlue())) / (6.0 * 255);
        return Math.min(1, variation / .12);
    }

    private static void accumulate(double[] sum, Color color, double weight) {
        sum[0] += color.getRed() * weight;
        sum[1] += color.getGreen() * weight;
        sum[2] += color.getBlue() * weight;
        sum[3] += weight;
    }

    private static Color average(double[] sum) {
        return new Color((int) Math.round(sum[0] / sum[3]), (int) Math.round(sum[1] / sum[3]),
                (int) Math.round(sum[2] / sum[3]));
    }

    private static Color readableTint(double hue, double saturation, double lightness, Color background) {
        Color tint = hsl(hue, saturation, lightness);
        while (contrast(tint, background) < 4.5 && lightness < .98) {
            lightness += .005;
            tint = hsl(hue, saturation, lightness);
        }
        return tint;
    }

    private static double hueDistance(double a, double b) {
        double distance = Math.abs(a - b);
        return Math.min(distance, 1 - distance);
    }

    private static double[] toHsl(Color color) {
        double r = color.getRed() / 255.0, g = color.getGreen() / 255.0, b = color.getBlue() / 255.0;
        double max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        double lightness = (max + min) / 2, delta = max - min;
        if (delta == 0) return new double[] { 0, 0, lightness };
        double saturation = delta / (1 - Math.abs(2 * lightness - 1));
        double hue = max == r ? ((g - b) / delta + (g < b ? 6 : 0))
                : max == g ? ((b - r) / delta + 2) : ((r - g) / delta + 4);
        return new double[] { hue / 6, saturation, lightness };
    }

    private static Color hsl(double hue, double saturation, double lightness) {
        double chroma = (1 - Math.abs(2 * lightness - 1)) * saturation;
        double h = hue * 6, x = chroma * (1 - Math.abs(h % 2 - 1));
        double r = 0, g = 0, b = 0;
        if (h < 1) { r = chroma; g = x; }
        else if (h < 2) { r = x; g = chroma; }
        else if (h < 3) { g = chroma; b = x; }
        else if (h < 4) { g = x; b = chroma; }
        else if (h < 5) { r = x; b = chroma; }
        else { r = chroma; b = x; }
        double m = lightness - chroma / 2;
        return new Color((int) Math.round((r + m) * 255), (int) Math.round((g + m) * 255),
                (int) Math.round((b + m) * 255));
    }

    private static double contrast(Color first, Color second) {
        double a = luminance(first), b = luminance(second);
        return (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
    }

    private static double luminance(Color color) {
        return .2126 * linear(color.getRed()) + .7152 * linear(color.getGreen()) + .0722 * linear(color.getBlue());
    }

    private static double linear(int channel) {
        double value = channel / 255.0;
        return value <= .04045 ? value / 12.92 : Math.pow((value + .055) / 1.055, 2.4);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String hex(Color color) {
        return String.format("#%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue());
    }
}
