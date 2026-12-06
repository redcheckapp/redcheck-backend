package com.redcheck.backend.dto.response;

import java.time.LocalDate;

// Oldest and newest snapshot dates of the user; both null without history.
public record DayHistoryBoundsResponseDTO(LocalDate firstDate, LocalDate lastDate) {}
