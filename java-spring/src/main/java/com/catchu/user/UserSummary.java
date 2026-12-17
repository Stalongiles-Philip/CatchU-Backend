package com.catchu.user;

import com.catchu.city.CityResponse;
import java.util.UUID;

/** What other people are allowed to see about a user. */
public record UserSummary(UUID id, String displayName, CityResponse city) {}
