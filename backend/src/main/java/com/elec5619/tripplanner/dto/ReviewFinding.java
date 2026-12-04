package com.elec5619.tripplanner.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * One problem the review identified (FR-R1, AC-R1).
 *
 * @param date        the day the finding affects. AC-R1 requires every finding
 *                    to name one, so it is not nullable: a finding that could
 *                    not be tied to a day is dropped rather than shown without
 *                    one.
 * @param activityIds the activities the finding is about, as real ids. The
 *                    model answers with the position numbers the prompt gave
 *                    it and they are translated here, so a finding can only
 *                    ever point at an activity that exists. Empty for a
 *                    finding about a day rather than about activities, such as
 *                    an empty day.
 */
public record ReviewFinding(
        LocalDate date,
        ReviewCategory category,
        String summary,
        List<Long> activityIds
) {}
