package com.elec5619.tripplanner.dto;

import java.util.List;

public record PresenceResponse(
        long revision,
        List<PresenceMember> otherMembers,
        boolean changedByAnotherMember
) {}
