package com.catchu.user;

import com.catchu.city.CityResponse;
import java.util.UUID;

/** The signed-in user. Name and city are null until onboarding is complete. */
public record MeResponse(
        UUID id, String displayName, CityResponse city, boolean onboardingComplete) {}
