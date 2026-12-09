package com.manaroute.identity;

import com.manaroute.user.UserAccount;
import com.manaroute.user.UserAccountRepository;
import com.manaroute.user.UserRole;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

// Registered only by the explicit one-shot operator command.
class AdminProvisioningService {

    private final JdbcTemplate jdbc;
    private final UserAccountRepository users;
    private final IdentityInput input;
    private final PasswordEncoder passwords;

    AdminProvisioningService(JdbcTemplate jdbc, UserAccountRepository users, IdentityInput input,
                             PasswordEncoder passwords) {
        this.jdbc = jdbc;
        this.users = users;
        this.input = input;
        this.passwords = passwords;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result provision(String submittedEmail, String password) {
        String email = input.email(submittedEmail);
        IdentityInput.password(password);
        jdbc.execute("LOCK TABLE users IN EXCLUSIVE MODE");
        var existingAdministrator = users.findFirstByRoleOrderByIdAsc(UserRole.ADMIN);
        if (existingAdministrator.isPresent()) {
            var administrator = existingAdministrator.orElseThrow();
            if (administrator.getEmail().equals(email)) {
                return new Result(administrator.getId(), false);
            }
            throw new ProvisioningRefused();
        }

        if (users.findByEmail(email).isPresent()) {
            throw new ProvisioningRefused();
        }
        var administrator = users.save(new UserAccount("Administrator", email, passwords.encode(password), null,
                UserRole.ADMIN, true));
        return new Result(administrator.getId(), true);
    }

    record Result(long userId, boolean created) {
    }

    static final class ProvisioningRefused extends RuntimeException {
    }
}
