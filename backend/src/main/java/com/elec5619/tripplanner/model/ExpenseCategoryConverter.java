package com.elec5619.tripplanner.model;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class ExpenseCategoryConverter
        implements AttributeConverter<ExpenseCategory, String> {

    @Override
    public String convertToDatabaseColumn(ExpenseCategory category) {
        return category == null ? null : category.getLabel();
    }

    @Override
    public ExpenseCategory convertToEntityAttribute(String label) {
        if (label == null) {
            return null;
        }

        return ExpenseCategory.fromLabel(label)
                .orElseThrow(() -> new IllegalStateException(
                        "Unknown expense category in database: " + label));
    }
}
