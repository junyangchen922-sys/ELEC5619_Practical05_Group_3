package com.elec5619.tripplanner.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * The fixed set of spending categories defined by FR-E16.
 *
 * The label is what the API accepts and returns and what is stored in the
 * database, so that it matches the CHECK constraint proposed in INFRA-14.
 */
public enum ExpenseCategory {

    TRANSPORT("Transport"),
    ACCOMMODATION("Accommodation"),
    FOOD_AND_DINING("Food & Dining"),
    ACTIVITIES("Activities"),
    SHOPPING("Shopping");

    private final String label;

    ExpenseCategory(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static Optional<ExpenseCategory> fromLabel(String label) {
        return Arrays.stream(values())
                .filter(category -> category.label.equals(label))
                .findFirst();
    }
}
