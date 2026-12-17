package com.catchu.friends;

import com.catchu.auth.CurrentUser;
import com.catchu.shared.ItemList;
import com.catchu.user.UserSummary;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class FriendController {

    private final FriendService friends;

    FriendController(FriendService friends) {
        this.friends = friends;
    }

    @GetMapping("/v1/friends")
    ItemList<UserSummary> list(
            @CurrentUser UUID userId, @RequestParam(defaultValue = "city") String scope) {
        return new ItemList<>(friends.list(userId, FriendScope.parse(scope)));
    }
}
