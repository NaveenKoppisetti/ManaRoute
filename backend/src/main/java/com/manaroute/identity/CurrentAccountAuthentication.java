package com.manaroute.identity;

import java.util.List;

import com.manaroute.common.api.DatabaseFailure;
import com.manaroute.user.UserAccount;
import com.manaroute.user.UserAccountRepository;
import com.manaroute.user.UserRole;
import jakarta.persistence.PersistenceException;
import org.springframework.core.convert.converter.Converter;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;

@Component
public class CurrentAccountAuthentication implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserAccountRepository users;

    CurrentAccountAuthentication(UserAccountRepository users) {
        this.users = users;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        UserAccount account;
        try {
            account = users.findById(Long.valueOf(jwt.getSubject())).filter(UserAccount::isActive)
                    .orElseThrow(() -> new InvalidBearerTokenException("The account is unavailable."));
        } catch (DataAccessException | TransactionException | PersistenceException exception) {
            throw new AccountLookupFailure(exception);
        }
        var principal = new Principal(account.getId(), account.getRole());
        var authority = new SimpleGrantedAuthority("ROLE_" + account.getRole().name());
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of(authority));
    }

    static final class AccountLookupFailure extends OAuth2AuthenticationException {

        private final DatabaseFailure problem;

        AccountLookupFailure(RuntimeException cause) {
            super(new OAuth2Error("account_lookup_failed"), "Account lookup failed.", cause);
            this.problem = DatabaseFailure.classify(cause);
        }

        DatabaseFailure problem() {
            return problem;
        }
    }

    public record Principal(long userId, UserRole role) implements java.security.Principal {
        @Override
        public String getName() {
            return Long.toString(userId);
        }
    }
}
