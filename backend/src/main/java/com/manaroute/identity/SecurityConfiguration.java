package com.manaroute.identity;

import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.List;

import com.manaroute.common.api.ApiProblems;
import com.manaroute.vehicle.AdminVehicleController;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.cors.DefaultCorsProcessor;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import static com.manaroute.driver.AdminDriverController.APPROVAL;
import static com.manaroute.driver.AdminDriverController.DRIVERS;
import static com.manaroute.driver.DriverManagementController.AVAILABILITY;
import static com.manaroute.driver.DriverManagementController.PROFILE;
import static com.manaroute.identity.IdentityController.DRIVER_REGISTRATION;
import static com.manaroute.identity.IdentityController.LOGIN;
import static com.manaroute.identity.IdentityController.PASSENGER_REGISTRATION;
import static com.manaroute.identity.IdentityController.SELF;
import static com.manaroute.location.LocationCatalogController.ADMIN_LOCATION;
import static com.manaroute.location.LocationCatalogController.ADMIN_LOCATIONS;
import static com.manaroute.location.LocationCatalogController.LOCATION;
import static com.manaroute.location.LocationCatalogController.LOCATIONS;
import static com.manaroute.route.RouteCatalogController.ADMIN_ROUTES;
import static com.manaroute.route.RouteCatalogController.RETIRE;
import static com.manaroute.route.RouteCatalogController.ROUTE;
import static com.manaroute.route.RouteCatalogController.ROUTES;
import static com.manaroute.route.RouteCatalogController.VERSIONS;
import static com.manaroute.vehicle.AdminVehicleController.VERIFICATION;
import static com.manaroute.vehicle.VehicleManagementController.VEHICLE;
import static com.manaroute.vehicle.VehicleManagementController.VEHICLES;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class SecurityConfiguration {

    private final JacksonJsonHttpMessageConverter problemWriter = new JacksonJsonHttpMessageConverter();

    @Bean
    SecurityFilterChain identitySecurity(HttpSecurity http, JwtTokens tokens,
                                         CurrentAccountAuthentication currentAccount, Environment environment,
                                         @Value("${manaroute.cors-origins}") String configuredOrigins) {
        var paths = PathPatternRequestMatcher.withDefaults();
        var self = new OrRequestMatcher(paths.matcher(HttpMethod.GET, SELF), paths.matcher(HttpMethod.PATCH, SELF));
        var management = new OrRequestMatcher(
                paths.matcher(HttpMethod.GET, PROFILE), paths.matcher(HttpMethod.PATCH, AVAILABILITY),
                paths.matcher(HttpMethod.GET, VEHICLES), paths.matcher(HttpMethod.POST, VEHICLES),
                paths.matcher(HttpMethod.PATCH, VEHICLE));
        var administration = new OrRequestMatcher(
                paths.matcher(HttpMethod.GET, DRIVERS), paths.matcher(HttpMethod.PATCH, APPROVAL),
                paths.matcher(HttpMethod.GET, AdminVehicleController.VEHICLES),
                paths.matcher(HttpMethod.PATCH, VERIFICATION),
                paths.matcher(HttpMethod.POST, ADMIN_LOCATIONS), paths.matcher(HttpMethod.PATCH, ADMIN_LOCATION),
                paths.matcher(HttpMethod.POST, ADMIN_ROUTES), paths.matcher(HttpMethod.POST, VERSIONS),
                paths.matcher(HttpMethod.POST, RETIRE));
        var catalog = new OrRequestMatcher(paths.matcher(HttpMethod.GET, LOCATIONS),
                paths.matcher(HttpMethod.GET, LOCATION), paths.matcher(HttpMethod.GET, ROUTES),
                paths.matcher(HttpMethod.GET, ROUTE));
        var protectedRoutes = new OrRequestMatcher(self, management, administration);
        var bearerRoutes = new OrRequestMatcher(protectedRoutes, catalog);
        var bearer = new DefaultBearerTokenResolver();

        return http
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .addFilterAt(cors(configuredOrigins, environment.matchesProfiles("prod")), CorsFilter.class)
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) -> {
                            if (protectedRoutes.matches(request)) {
                                String code = exception instanceof InsufficientAuthenticationException
                                        ? "AUTH_REQUIRED" : "INVALID_TOKEN";
                                writeAuthenticationProblem(response, code);
                            } else {
                                writeProblem(new ServletServerHttpResponse(response),
                                        HttpStatus.FORBIDDEN, "ACCESS_DENIED");
                            }
                        })
                        .accessDeniedHandler((request, response, exception) ->
                                writeProblem(new ServletServerHttpResponse(response),
                                        HttpStatus.FORBIDDEN, "ACCESS_DENIED")))
                .oauth2ResourceServer(resource -> resource
                        .bearerTokenResolver(request -> bearerRoutes.matches(request) ? bearer.resolve(request) : null)
                        .authenticationEntryPoint((request, response, exception) -> {
                            if (exception instanceof CurrentAccountAuthentication.AccountLookupFailure lookup) {
                                var problem = lookup.problem();
                                writeProblem(new ServletServerHttpResponse(response), problem.status(), problem.name());
                            } else {
                                writeAuthenticationProblem(response, isExpired(exception)
                                        ? "TOKEN_EXPIRED" : "INVALID_TOKEN");
                            }
                        })
                        .jwt(jwt -> jwt.decoder(tokens.decoder()).jwtAuthenticationConverter(currentAccount)))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                        .requestMatchers(HttpMethod.POST, PASSENGER_REGISTRATION, DRIVER_REGISTRATION, LOGIN)
                        .permitAll()
                        .requestMatchers(catalog).permitAll()
                        .requestMatchers(self).authenticated()
                        .requestMatchers(management).hasRole("DRIVER")
                        .requestMatchers(administration).hasRole("ADMIN")
                        .anyRequest().denyAll())
                .build();
    }

    private static boolean isExpired(Exception exception) {
        return exception.getCause() instanceof JwtValidationException validation
                && validation.getErrors().stream().anyMatch(error -> JwtTokens.EXPIRED.equals(error.getErrorCode()));
    }

    private void writeAuthenticationProblem(HttpServletResponse response, String code) throws IOException {
        var output = new ServletServerHttpResponse(response);
        output.getHeaders().set(HttpHeaders.WWW_AUTHENTICATE,
                "AUTH_REQUIRED".equals(code) ? "Bearer" : "Bearer error=\"invalid_token\"");
        writeProblem(output, HttpStatus.UNAUTHORIZED, code);
    }

    private void writeProblem(ServerHttpResponse response, HttpStatus status, String code) throws IOException {
        response.setStatusCode(status);
        response.getHeaders().setCacheControl("no-store");
        problemWriter.write(ApiProblems.forCode(status, code), MediaType.APPLICATION_PROBLEM_JSON, response);
        response.flush();
    }

    private CorsFilter cors(String configured, boolean production) {
        var origins = configured.isBlank() ? List.<String>of()
                : Arrays.stream(configured.split(",", -1)).map(String::strip).toList();
        if (production && origins.isEmpty()) {
            throw invalidOrigins();
        }
        for (String origin : origins) {
            validateOrigin(origin, production);
        }
        var source = new UrlBasedCorsConfigurationSource();
        for (String path : List.of(PASSENGER_REGISTRATION, DRIVER_REGISTRATION, LOGIN)) {
            source.registerCorsConfiguration(path, corsPolicy(origins, List.of("POST")));
        }
        source.registerCorsConfiguration(SELF, corsPolicy(origins, List.of("GET", "PATCH")));
        source.registerCorsConfiguration(PROFILE, corsPolicy(origins, List.of("GET")));
        source.registerCorsConfiguration(AVAILABILITY, corsPolicy(origins, List.of("PATCH")));
        source.registerCorsConfiguration(VEHICLES, corsPolicy(origins, List.of("GET", "POST")));
        source.registerCorsConfiguration(VEHICLE, corsPolicy(origins, List.of("PATCH")));
        source.registerCorsConfiguration(DRIVERS, corsPolicy(origins, List.of("GET")));
        source.registerCorsConfiguration(APPROVAL, corsPolicy(origins, List.of("PATCH")));
        source.registerCorsConfiguration(AdminVehicleController.VEHICLES,
                corsPolicy(origins, List.of("GET")));
        source.registerCorsConfiguration(VERIFICATION, corsPolicy(origins, List.of("PATCH")));
        for (String path : List.of(LOCATIONS, LOCATION, ROUTES, ROUTE)) {
            source.registerCorsConfiguration(path, corsPolicy(origins, List.of("GET")));
        }
        for (String path : List.of(ADMIN_LOCATIONS, ADMIN_ROUTES, VERSIONS, RETIRE)) {
            source.registerCorsConfiguration(path, corsPolicy(origins, List.of("POST")));
        }
        source.registerCorsConfiguration(ADMIN_LOCATION, corsPolicy(origins, List.of("PATCH")));
        var filter = new CorsFilter(source);
        filter.setCorsProcessor(new DefaultCorsProcessor() {
            @Override
            public boolean processRequest(CorsConfiguration config, HttpServletRequest request,
                                          HttpServletResponse response) throws IOException {
                if (config == null && CorsUtils.isPreFlightRequest(request)) {
                    rejectRequest(new ServletServerHttpResponse(response));
                    return false;
                }
                return super.processRequest(config, request, response);
            }

            @Override
            protected void rejectRequest(ServerHttpResponse response) throws IOException {
                writeProblem(response, HttpStatus.FORBIDDEN, "ACCESS_DENIED");
            }
        });
        return filter;
    }

    private static CorsConfiguration corsPolicy(List<String> origins, List<String> methods) {
        var config = new CorsConfiguration();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(methods);
        config.setAllowedHeaders(List.of("Content-Type", "Authorization", "Idempotency-Key"));
        config.setExposedHeaders(List.of("Location", "Retry-After"));
        config.setAllowCredentials(false);
        return config;
    }

    private static void validateOrigin(String origin, boolean production) {
        URI uri;
        try {
            uri = URI.create(origin);
        } catch (IllegalArgumentException exception) {
            throw invalidOrigins();
        }
        if (uri.getHost() == null || uri.getRawUserInfo() != null || !uri.getRawPath().isEmpty()
                || uri.getRawQuery() != null || uri.getRawFragment() != null || uri.getPort() > 65535
                || !("https".equals(uri.getScheme()) || (!production && "http".equals(uri.getScheme())))) {
            throw invalidOrigins();
        }
    }

    private static IllegalStateException invalidOrigins() {
        return new IllegalStateException("Configure exact CORS origins, using HTTPS in production.");
    }
}
