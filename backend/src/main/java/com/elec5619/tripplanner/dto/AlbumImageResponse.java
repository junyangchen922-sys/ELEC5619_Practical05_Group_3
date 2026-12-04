package com.elec5619.tripplanner.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record AlbumImageResponse(Long id, Long uploadedBy, LocalDateTime createdAt,
                                 boolean canDelete, String caption, LocalDate photoDate) {}
