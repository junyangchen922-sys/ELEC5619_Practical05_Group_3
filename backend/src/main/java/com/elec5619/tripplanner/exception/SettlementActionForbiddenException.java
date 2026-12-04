package com.elec5619.tripplanner.exception;

/** UC-E3 E3: raised when the caller is not the party allowed to act (AC-E12). */
public class SettlementActionForbiddenException extends RuntimeException {

    public SettlementActionForbiddenException(String message) {
        super(message);
    }
}
