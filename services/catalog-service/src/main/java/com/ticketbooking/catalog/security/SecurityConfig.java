package com.ticketbooking.catalog.security;

import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Copy of the user-service resource-server setup. Both services share JWT_SECRET and the issuer
 * ticket-booking/user-service, so a token issued at login is accepted here without calling
 * user-service. The API gateway and RS256 public keys will replace this copy later.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            List<String> roles = jwt.getClaimAsStringList("roles");
            if (roles == null) {
                return List.<GrantedAuthority>of();
            }
            return roles.stream()
                    .filter(role -> role != null && !role.isBlank())
                    .map(role -> role.startsWith("ROLE_") ? role : "ROLE_" + role)
                    .map(SimpleGrantedAuthority::new)
                    .map(GrantedAuthority.class::cast)
                    .toList();
        });
        return converter;
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter jwtAuthenticationConverter,
            AuthenticationEntryPoint authenticationEntryPoint,
            AccessDeniedHandler accessDeniedHandler,
            Environment environment) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/cities", "/api/v1/events", "/api/v1/events/**", "/api/v1/shows/**")
                            .permitAll()
                            .requestMatchers(HttpMethod.POST, "/api/v1/search/ai").permitAll()
                            .requestMatchers("/actuator/health", "/actuator/info", "/error").permitAll()
                            .requestMatchers("/api/v1/admin/**").hasRole("ADMIN");
                    if (environment.matchesProfiles("local")) {
                        auth.requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**")
                                .permitAll();
                    }
                    auth.anyRequest().authenticated();
                })
                .exceptionHandling(handler -> handler
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)))
                .build();
    }

    @Bean
    AuthenticationEntryPoint authenticationEntryPoint(ObjectProvider<HandlerExceptionResolver> resolvers) {
        return (request, response, exception) -> resolve(resolvers).resolveException(request, response, null, exception);
    }

    @Bean
    AccessDeniedHandler accessDeniedHandler(ObjectProvider<HandlerExceptionResolver> resolvers) {
        return (request, response, exception) -> resolve(resolvers).resolveException(request, response, null, exception);
    }

    private static HandlerExceptionResolver resolve(ObjectProvider<HandlerExceptionResolver> resolvers) {
        return resolvers.orderedStream()
                .filter(resolver -> resolver.getClass().getName().contains("HandlerExceptionResolverComposite"))
                .findFirst()
                .orElseGet(resolvers::getObject);
    }
}
