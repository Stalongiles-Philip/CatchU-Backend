package com.catchu.user;

import com.catchu.city.CityResponse;
import com.catchu.city.CityService;
import com.catchu.shared.BadRequestException;
import com.catchu.shared.UnauthorizedException;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserService {

    private static final Comparator<UserSummary> BY_NAME =
            Comparator.comparing((UserSummary user) -> user.displayName().toLowerCase(Locale.ROOT))
                    .thenComparing(user -> user.id().toString());

    /** Longest name a user can choose (plan decision 2), counted in Unicode code points as the app does. */
    public static final int MAX_NAME_LENGTH = 25;

    private final UserRepository users;
    private final IdentityRepository identities;
    private final CityService cities;
    private final ApplicationEventPublisher events;

    UserService(
            UserRepository users,
            IdentityRepository identities,
            CityService cities,
            ApplicationEventPublisher events) {
        this.users = users;
        this.identities = identities;
        this.cities = cities;
        this.events = events;
    }

    public UserResponse getMe(UUID userId) {
        // A valid token for an account that no longer exists is also a 401.
        return toResponse(users.findById(userId).orElseThrow(UnauthorizedException::new));
    }

    /**
     * Changes what is given and keeps the rest (PATCH /v1/me).
     *
     * @param displayName the name friends see: 1 to {@value #MAX_NAME_LENGTH} characters once the
     *     spaces around it are removed (plan decision 2). Null keeps the name
     * @param onboardingCompleted only true is allowed: finishing onboarding cannot be undone. It needs
     *     a name, from this request or from before, and no city (plan decision 3). Null changes nothing
     */
    @Transactional
    public UserResponse updateMe(UUID userId, String displayName, Boolean onboardingCompleted) {
        User user = users.findById(userId).orElseThrow(UnauthorizedException::new);
        if (displayName != null) {
            user.rename(validName(displayName));
        }
        if (onboardingCompleted != null) {
            if (!onboardingCompleted) {
                throw new BadRequestException("onboardingCompleted can only be set to true");
            }
            if (user.getDisplayName() == null) {
                throw new BadRequestException("A name is needed to finish onboarding: send displayName too");
            }
            user.completeOnboarding();
        }
        return toResponse(user);
    }

    private static String validName(String name) {
        String stripped = name.strip();
        int length = stripped.codePointCount(0, stripped.length());
        if (length == 0 || length > MAX_NAME_LENGTH) {
            throw new BadRequestException("displayName must be 1 to " + MAX_NAME_LENGTH + " characters");
        }
        if (stripped.codePoints().anyMatch(Character::isISOControl)) {
            throw new BadRequestException("displayName cannot contain line breaks or control characters");
        }
        return stripped;
    }

    /**
     * Deletes the account and everything that belongs to it. Other modules remove their own data
     * when they get {@link AccountDeleted}. Sign-in identities, friend connections and refresh
     * tokens go with the user row (on delete cascade in the database), so every session ends.
     * An access token that was already issued stops working at once, because the account is gone (401).
     */
    @Transactional
    public void deleteAccount(UUID userId) {
        User user = users.findById(userId).orElseThrow(UnauthorizedException::new);
        events.publishEvent(new AccountDeleted(userId));
        users.delete(user);
    }

    /** The user's city, or null before onboarding. 401 if the account is gone. */
    public Long cityIdOf(UUID userId) {
        return users.findById(userId).orElseThrow(UnauthorizedException::new).getCityId();
    }

    /**
     * Finds or creates the account for a verified provider identity.
     *
     * <ol>
     *   <li>Known identity: its account.
     *   <li>New identity with a verified email that a verified identity of an existing account
     *       also has: that account, which gains this way of signing in.
     *   <li>Otherwise: a new account, which still needs onboarding.
     * </ol>
     *
     * <p>Two first sign-ins with the same identity at the same moment make one of them fail on
     * the unique key when the transaction commits; the caller retries it.
     */
    @Transactional
    public SignInResult signIn(ProviderIdentity identity) {
        Instant now = Instant.now();
        Optional<Identity> known = identities.findByProviderAndSubject(identity.provider(), identity.subject());
        if (known.isPresent()) {
            known.get().signedIn(identity, now);
            User user = users.findById(known.get().getUserId()).orElseThrow();
            user.fillMissing(identity);
            return new SignInResult(user.getId(), toResponse(user), false);
        }
        Optional<User> sameVerifiedEmail =
                identity.emailVerified() && identity.email() != null
                        ? identities.findVerifiedByEmail(identity.email()).stream()
                                .findFirst()
                                .flatMap(other -> users.findById(other.getUserId()))
                        : Optional.empty();
        User user = sameVerifiedEmail.orElseGet(() -> users.save(User.signedUpWith(identity)));
        user.fillMissing(identity);
        identities.save(new Identity(user.getId(), identity, now));
        return new SignInResult(user.getId(), toResponse(user), sameVerifiedEmail.isEmpty());
    }

    private UserResponse toResponse(User user) {
        UserResponse.City city = null;
        if (user.getCityId() != null) {
            CityResponse found = cities.findByIds(List.of(user.getCityId())).get(user.getCityId());
            city = new UserResponse.City(
                    String.valueOf(found.id()), found.name(), found.state(), found.countryCode());
        }
        List<IdentityProvider> providers =
                identities.findByUserIdOrderByCreatedAt(user.getId()).stream()
                        .map(Identity::getProvider)
                        .distinct()
                        .toList();
        return new UserResponse(
                user.getId().toString(),
                user.getDisplayName(),
                null, // phone sign-in comes with plan Day 25
                user.getEmail(),
                user.getAvatarUrl(),
                city,
                user.isOnboardingComplete(),
                providers);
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
