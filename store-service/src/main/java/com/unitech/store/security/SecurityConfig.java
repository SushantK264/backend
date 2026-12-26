package com.unitech.store.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import jakarta.servlet.DispatcherType;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((req, res, e) -> {
                    res.setStatus(HttpStatus.UNAUTHORIZED.value());
                    res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    res.setCharacterEncoding(StandardCharsets.UTF_8.name());
                    res.getWriter().write(String.format(
                            "{\"timestamp\":\"%s\",\"status\":401,\"code\":\"UNAUTHORIZED\",\"message\":\"Authentication required\",\"path\":\"%s\"}",
                            Instant.now().toString(), req.getRequestURI()));
                })
                .accessDeniedHandler((req, res, e) -> {
                    res.setStatus(HttpStatus.FORBIDDEN.value());
                    res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    res.setCharacterEncoding(StandardCharsets.UTF_8.name());
                    res.getWriter().write(String.format(
                            "{\"timestamp\":\"%s\",\"status\":403,\"code\":\"FORBIDDEN\",\"message\":\"Access denied for your role\",\"path\":\"%s\"}",
                            Instant.now().toString(), req.getRequestURI()));
                })
            )
            .authorizeHttpRequests(auth -> auth
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers("/error", "/actuator/health", "/actuator/info").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/store/**").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/store/requests").hasAnyAuthority("ROLE_ADMIN", "DEPT_PRODUCTION", "DEPT_STORE")
                .requestMatchers(HttpMethod.PUT, "/api/store/requests/by-order/**")
                    .hasAnyAuthority("ROLE_ADMIN", "DEPT_PRODUCTION", "DEPT_STORE")
                .requestMatchers(HttpMethod.DELETE, "/api/store/requests/by-order/**")
                    .hasAnyAuthority("ROLE_ADMIN", "DEPT_PRODUCTION", "DEPT_STORE")
                .requestMatchers("/api/store/requests/**").hasAnyAuthority("ROLE_ADMIN", "DEPT_STORE")
                .requestMatchers(HttpMethod.POST, "/api/store/adjustments").hasAnyAuthority("ROLE_ADMIN", "DEPT_PRODUCTION")
                .requestMatchers(HttpMethod.POST, "/api/store/issues/*/reverse").hasAnyAuthority("ROLE_ADMIN", "DEPT_STORE", "DEPT_PRODUCTION")
                .requestMatchers("/api/store/**").hasAnyAuthority("ROLE_ADMIN", "DEPT_STORE")
                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
