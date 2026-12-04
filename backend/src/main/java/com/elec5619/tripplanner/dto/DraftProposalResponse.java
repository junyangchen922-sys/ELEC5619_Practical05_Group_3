package com.elec5619.tripplanner.dto;

import java.util.List;

/**
 * A proposal held for preview (FR-D3). Nothing here has been written to the
 * shared itinerary, and other members cannot see it.
 *
 * itineraryVersion describes the shared itinerary as it stood when the proposal
 * was produced. Accepting returns it, which is how FR-D10 notices that another
 * member changed the itinerary while this proposal was being read. UC-C1 works
 * per activity because editing targets one; a proposal only adds, so what it
 * has to be checked against is the itinerary as a whole.
 */
public record DraftProposalResponse(
        String itineraryVersion,
        List<ProposedActivity> activities
) {}
