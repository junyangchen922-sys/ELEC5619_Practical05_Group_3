package com.elec5619.tripplanner.exception;

import com.elec5619.tripplanner.model.Activity;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class ActivityDuplicateException extends ResponseStatusException {
    private final Long conflictingActivityId;
    private final String conflictingActivityName;
    private final String conflictType;

    public ActivityDuplicateException(String message, Activity activity, String conflictType) {
        super(HttpStatus.BAD_REQUEST, message);
        this.conflictingActivityId = activity.getId();
        this.conflictingActivityName = activity.getName();
        this.conflictType = conflictType;
    }

    public Long getConflictingActivityId() { return conflictingActivityId; }
    public String getConflictingActivityName() { return conflictingActivityName; }
    public String getConflictType() { return conflictType; }
}
