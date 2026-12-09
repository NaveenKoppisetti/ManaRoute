package com.manaroute.identity;

import java.net.URI;

import com.manaroute.identity.IdentityDtos.AuthResponse;
import com.manaroute.identity.IdentityDtos.DriverRegistrationRequest;
import com.manaroute.identity.IdentityDtos.DriverRegistrationResponse;
import com.manaroute.identity.IdentityDtos.LoginRequest;
import com.manaroute.identity.IdentityDtos.PassengerRegistrationRequest;
import com.manaroute.identity.IdentityDtos.ProfilePatchRequest;
import com.manaroute.identity.IdentityDtos.UserResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class IdentityController {

    static final String PASSENGER_REGISTRATION = "/api/v1/auth/register/passenger";
    static final String DRIVER_REGISTRATION = "/api/v1/auth/register/driver";
    static final String LOGIN = "/api/v1/auth/login";
    static final String SELF = "/api/v1/users/me";

    private final RegistrationService registration;
    private final AccountService accounts;
    private final IdentityInput input;
    private final AuthRateLimiter limiter;

    IdentityController(RegistrationService registration, AccountService accounts, IdentityInput input,
                       AuthRateLimiter limiter) {
        this.registration = registration;
        this.accounts = accounts;
        this.input = input;
        this.limiter = limiter;
    }

    @PostMapping(PASSENGER_REGISTRATION)
    ResponseEntity<UserResponse> registerPassenger(@RequestBody PassengerRegistrationRequest request) {
        String email = input.email(request.email());
        limiter.checkAccount(true, email);
        return ResponseEntity.created(URI.create(SELF)).body(registration.passenger(request, email));
    }

    @PostMapping(DRIVER_REGISTRATION)
    ResponseEntity<DriverRegistrationResponse> registerDriver(@RequestBody DriverRegistrationRequest request) {
        String email = input.email(request.email());
        limiter.checkAccount(true, email);
        return ResponseEntity.created(URI.create(SELF)).body(registration.driver(request, email));
    }

    @PostMapping(LOGIN)
    AuthResponse login(@RequestBody LoginRequest request) {
        String email = input.email(request.email());
        limiter.checkAccount(false, email);
        return accounts.login(email, request.password());
    }

    @GetMapping(SELF)
    UserResponse profile(@AuthenticationPrincipal CurrentAccountAuthentication.Principal principal) {
        return accounts.profile(principal.userId());
    }

    @PatchMapping(SELF)
    UserResponse update(@AuthenticationPrincipal CurrentAccountAuthentication.Principal principal,
                        @RequestBody ProfilePatchRequest request) {
        return accounts.update(principal.userId(), request);
    }
}
