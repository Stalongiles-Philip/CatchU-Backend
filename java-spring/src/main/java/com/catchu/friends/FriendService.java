package com.catchu.friends;

import com.catchu.city.CityResponse;
import com.catchu.user.UserService;
import com.catchu.user.UserSummary;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class FriendService {

    private final ConnectionRepository connections;
    private final UserService users;

    FriendService(ConnectionRepository connections, UserService users) {
        this.connections = connections;
        this.users = users;
    }

    @Transactional(readOnly = true)
    List<UserSummary> list(UUID userId, FriendScope scope) {
        CityResponse myCity = users.getMe(userId).city();
        List<UserSummary> friends = users.findSummaries(connections.findFriendIds(userId));
        return switch (scope) {
            case ALL -> friends;
            case CITY -> friends.stream().filter(friend -> friend.city().equals(myCity)).toList();
        };
    }
}
