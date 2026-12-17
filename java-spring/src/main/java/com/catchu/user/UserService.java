package com.catchu.user;

import com.catchu.city.CityResponse;
import com.catchu.city.CityService;
import com.catchu.shared.UnauthorizedException;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserService {

    private static final Comparator<UserSummary> BY_NAME =
            Comparator.comparing((UserSummary user) -> user.displayName().toLowerCase(Locale.ROOT))
                    .thenComparing(user -> user.id().toString());

    private final UserRepository users;
    private final CityService cities;

    UserService(UserRepository users, CityService cities) {
        this.users = users;
        this.cities = cities;
    }

    public MeResponse getMe(UUID userId) {
        // A valid token for an account that no longer exists is also a 401.
        User user = users.findById(userId).orElseThrow(UnauthorizedException::new);
        CityResponse city =
                user.getCityId() == null
                        ? null
                        : cities.findByIds(List.of(user.getCityId())).get(user.getCityId());
        return new MeResponse(user.getId(), user.getDisplayName(), city, user.isOnboardingComplete());
    }

    /** Sorted by name. Skips people who have not finished onboarding. */
    public List<UserSummary> findSummaries(Collection<UUID> ids) {
        List<User> found = users.findByIdInAndOnboardingCompleteTrue(Set.copyOf(ids));
        Set<Long> cityIds = found.stream().map(User::getCityId).collect(Collectors.toSet());
        Map<Long, CityResponse> cityById = cities.findByIds(cityIds);
        return found.stream()
                .map(user ->
                        new UserSummary(
                                user.getId(), user.getDisplayName(), cityById.get(user.getCityId())))
                .sorted(BY_NAME)
                .toList();
    }
}
