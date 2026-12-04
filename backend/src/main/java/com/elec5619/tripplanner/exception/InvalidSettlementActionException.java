package com.elec5619.tripplanner.exception;

/** UC-E3 E2: raised when a transfer is not in a state the requested action allows. */
public class InvalidSettlementActionException extends RuntimeException {

    public InvalidSettlementActionException(String message) {
        super(message);
    }
}
