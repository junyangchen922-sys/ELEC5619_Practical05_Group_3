package com.elec5619.tripplanner.destination;

import java.text.Normalizer;
import java.util.Locale;

/** Shared country parsing; no dependency on an LLM adapter or vendor. */
public final class DestinationCountries {
    private DestinationCountries() {}
    public static String countryCode(String input) {
        if (input == null || input.isBlank()) return null;
        String value = normalize(input);
        if (value.equals("uk") || value.equals("britain")) return "GB";
        if (value.equals("usa") || value.equals("united states of america")) return "US";
        for (String code : Locale.getISOCountries()) {
            Locale country = new Locale("", code);
            if (value.equals(normalize(code)) || value.equals(normalize(country.getISO3Country()))
                    || value.equals(normalize(country.getDisplayCountry(Locale.ENGLISH)))
                    || value.equals(normalize(country.getDisplayCountry(Locale.SIMPLIFIED_CHINESE)))) return code;
        }
        return null;
    }
    private static String normalize(String value) {
        return Normalizer.normalize(value.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
