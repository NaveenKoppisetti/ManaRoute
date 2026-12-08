package com.manaroute.user;

import java.util.Optional;

import org.springframework.data.repository.Repository;

public interface UserAccountRepository extends Repository<UserAccount, Long> {

    UserAccount save(UserAccount account);

    Optional<UserAccount> findById(Long id);

    Optional<UserAccount> findByEmail(String normalizedEmail);
}
