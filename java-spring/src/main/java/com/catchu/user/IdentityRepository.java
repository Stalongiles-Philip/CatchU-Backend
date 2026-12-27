package com.catchu.user;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface IdentityRepository extends JpaRepository<Identity, UUID> {

    Optional<Identity> findByProviderAndSubject(IdentityProvider provider, String subject);

    List<Identity> findByUserIdOrderByCreatedAt(UUID userId);

    @Query("""
            select i from Identity i
            where lower(i.email) = lower(:email) and i.emailVerified = true
            order by i.createdAt""")
    List<Identity> findVerifiedByEmail(String email);
}
