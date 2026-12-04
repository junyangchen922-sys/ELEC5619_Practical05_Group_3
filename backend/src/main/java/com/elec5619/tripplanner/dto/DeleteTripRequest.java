package com.elec5619.tripplanner.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.deser.std.StdDeserializer;

/** The confirmation is intentionally case- and whitespace-sensitive. */
public record DeleteTripRequest(
        @NotBlank @Size(max = 150)
        @JsonDeserialize(using = ConfirmationNameDeserializer.class)
        String confirmationName
) {
    /** A JSON number or boolean must never be accepted as a typed trip name. */
    public static final class ConfirmationNameDeserializer extends StdDeserializer<String> {
        public ConfirmationNameDeserializer() {
            super(String.class);
        }

        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.currentToken() != JsonToken.VALUE_STRING) {
                return context.reportInputMismatch(String.class,
                        "confirmationName must be a string");
            }
            return parser.getString();
        }
    }
}
