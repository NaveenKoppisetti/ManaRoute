package com.manaroute.identity;

import java.util.UUID;

import com.manaroute.common.api.ApiFailure;
import com.manaroute.user.UserAccount;
import com.manaroute.user.UserAccountRepository;
import com.manaroute.identity.IdentityDtos.AuthResponse;
import com.manaroute.identity.IdentityDtos.ProfilePatchRequest;
import com.manaroute.identity.IdentityDtos.UserResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccountService {

    private final UserAccountRepository users;
    private final PasswordEncoder passwords;
    private final JwtTokens tokens;
    private final String dummyHash;

    AccountService(UserAccountRepository users, PasswordEncoder passwords, JwtTokens tokens) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    AuthResponse login(String normalizedEmail, String password) {
        IdentityInput.password(password);
        var account = users.findByEmail(normalizedEmail).orElse(null);
        boolean matches = passwords.matches(password, account == null ? dummyHash : account.getPasswordHash());
        if (!matches || account == null || !account.isActive()) {
            throw new ApiFailure(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
        }
        return tokens.issue(account);
    }

    UserResponse profile(long userId) {
        return UserResponse.from(requireActive(users.findById(userId).orElse(null)));
    }

    @Transactional
    public UserResponse update(long userId, ProfilePatchRequest request) {
        var account = requireActive(users.findByIdForUpdate(userId).orElse(null));
        request.applyTo(account);
        return UserResponse.from(account);
    }

    private static UserAccount requireActive(UserAccount account) {
        if (account == null || !account.isActive()) {
            throw new ApiFailure(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN");
        }
        return account;
    }
}
