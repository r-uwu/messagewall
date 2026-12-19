package com.event.messagewall;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;

@Configuration
@EnableWebSecurity
public class SecurityConfig {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
    @Bean UserDetailsService users(PasswordEncoder encoder, @Value("${app.admin.password}") String password) {
        if (password.length() < 12 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw new IllegalArgumentException("ADMIN_PASSWORD: use 12+ characters, at most 72 UTF-8 bytes");
        return new InMemoryUserDetailsManager(User.withUsername("admin")
                .password(encoder.encode(password)).roles("ADMIN").build());
    }
    @Bean SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(a -> a
                .requestMatchers("/admin", "/admin/**").hasRole("ADMIN")
                .requestMatchers("/", "/wall", "/write", "/edit", "/edit/**", "/images/**", "/css/**", "/js/**", "/error").permitAll()
                .anyRequest().denyAll())
            .formLogin(f -> f.defaultSuccessUrl("/admin", false))
            .logout(l -> l.logoutSuccessUrl("/wall"))
            .build();
    }
}
