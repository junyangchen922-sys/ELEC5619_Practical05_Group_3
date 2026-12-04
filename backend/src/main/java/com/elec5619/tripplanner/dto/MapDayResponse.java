package com.elec5619.tripplanner.dto;

import java.time.LocalDate;
import java.util.List;

public record MapDayResponse(LocalDate date, List<ActivityResponse> activities) {}
