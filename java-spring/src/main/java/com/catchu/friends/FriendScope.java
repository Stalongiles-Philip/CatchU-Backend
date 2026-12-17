package com.catchu.friends;

import com.catchu.shared.BadRequestException;

enum FriendScope {
    CITY,
    ALL;

    static FriendScope parse(String value) {
        return switch (value) {
            case "city" -> CITY;
            case "all" -> ALL;
            default -> throw new BadRequestException("scope must be one of: city, all");
        };
    }
}
