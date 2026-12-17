package com.catchu.user;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface UserRepository extends JpaRepository<User, UUID> {

    List<User> findByIdInAndOnboardingCompleteTrue(Collection<UUID> ids);
}
