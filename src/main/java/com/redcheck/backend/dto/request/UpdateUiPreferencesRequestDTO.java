package com.redcheck.backend.dto.request;

import com.redcheck.backend.entity.User;
import lombok.Builder;

// A null or missing field keeps its stored value.
@Builder
public record UpdateUiPreferencesRequestDTO(
        User.UiStyle uiStyle,
        User.UiLayout uiLayout
) {}
