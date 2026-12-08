package com.manaroute.config;

import java.io.IOException;

import com.manaroute.common.api.ApiProblems;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {

    private final JacksonJsonHttpMessageConverter problemWriter = new JacksonJsonHttpMessageConverter();

    @Bean
    SecurityFilterChain foundationSecurity(HttpSecurity http) {
        return http
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                // The foundation permits only a read-only probe and accepts no authenticated sessions.
                .csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) -> writeDenied(response))
                        .accessDeniedHandler((request, response, exception) -> writeDenied(response)))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                        .anyRequest().denyAll())
                .build();
    }

    private void writeDenied(HttpServletResponse response) throws IOException {
        response.setStatus(HttpStatus.FORBIDDEN.value());
        var output = new ServletServerHttpResponse(response);
        problemWriter.write(ApiProblems.forStatus(HttpStatus.FORBIDDEN), MediaType.APPLICATION_PROBLEM_JSON, output);
        output.flush();
    }
}
