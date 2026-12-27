package com.catchu.signin;

import com.catchu.auth.SessionService;
import com.catchu.user.ProviderIdentity;
import com.catchu.user.SignInResult;
import com.catchu.user.UserService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
class SignInService {

    private final UserService users;
    private final SessionService sessions;

    SignInService(UserService users, SessionService sessions) {
        this.users = users;
        this.sessions = sessions;
    }

    AuthSession signIn(ProviderIdentity identity) {
        SignInResult result;
        try {
            result = users.signIn(identity);
        } catch (DataIntegrityViolationException e) {
            // The same person's first sign-in also ran on another request and created the identity
            // first. Now it exists, so this finds it.
            result = users.signIn(identity);
        }
        return new AuthSession(sessions.start(result.userId()), result.user(), result.isNewUser());
    }
}
