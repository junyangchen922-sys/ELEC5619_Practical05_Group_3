package com.elec5619.tripplanner.destination;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.deser.std.StdDeserializer;

/** Reject fractional JSON values instead of silently coercing them to an integer. */
public final class TravellerCountDeserializer extends StdDeserializer<Integer> {
    public TravellerCountDeserializer() {
        super(Integer.class);
    }

    @Override
    public Integer deserialize(JsonParser parser, DeserializationContext context) {
        if (parser.currentToken() != JsonToken.VALUE_NUMBER_INT) {
            return context.reportInputMismatch(Integer.class, "Choose a whole number of travellers.");
        }
        return parser.getIntValue();
    }
}
