package com.elec5619.tripplanner.validation;

import java.util.regex.Pattern;

public final class PasswordRules {
    // Match JavaScript whitespace, plus Unicode NEL, consistently on both clients.
    private static final Pattern EDGE = Pattern.compile("^[\\s\\p{Z}\\u0085\\uFEFF]+|[\\s\\p{Z}\\u0085\\uFEFF]+$");
    private static final Pattern SPACE = Pattern.compile("[\\s\\p{Z}\\u0085\\uFEFF]");
    private PasswordRules() {}
    public static String normalize(String value) {
        return value == null ? null : EDGE.matcher(value).replaceAll("");
    }
    public static boolean containsWhitespace(String value) {
        return SPACE.matcher(value).find();
    }
}
