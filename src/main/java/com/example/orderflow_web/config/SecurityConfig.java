package com.example.orderflow_web.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

        @Bean
        public PasswordEncoder passwordEncoder() {
                return PasswordEncoderFactories.createDelegatingPasswordEncoder();
        }

        @Bean
        public UserDetailsService users(
                        PasswordEncoder passwordEncoder,
                        @Value("${app.security.user1-password}") String user1Password,
                        @Value("${app.security.user2-password}") String user2Password,
                        @Value("${app.security.admin-password}") String adminPassword) {

                UserDetails user1 = User.builder()
                                .username("gleb")
                                .password(passwordEncoder.encode(user1Password))
                                .roles("USER")
                                .build();

                UserDetails user2 = User.builder()
                                .username("student")
                                .password(passwordEncoder.encode(user2Password))
                                .roles("USER")
                                .build();

                UserDetails admin = User.builder()
                                .username("admin")
                                .password(passwordEncoder.encode(adminPassword))
                                .roles("USER", "ADMIN")
                                .build();

                return new InMemoryUserDetailsManager(user1, user2, admin);
        }

        @Bean
        public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
                http.csrf(csrf -> csrf.disable());

                http.authorizeHttpRequests(authorize -> authorize
                                .requestMatchers(HttpMethod.GET,
                                                "/actuator/health/liveness",
                                                "/actuator/health/readiness")
                                .permitAll()
                                .requestMatchers(HttpMethod.POST, "/products").hasRole("ADMIN")
                                .requestMatchers(HttpMethod.PUT, "/products/**").hasRole("ADMIN")
                                .requestMatchers(HttpMethod.DELETE, "/products/**").hasRole("ADMIN")
                                .anyRequest().authenticated());

                http.httpBasic(Customizer.withDefaults());

                return http.build();
        }
}
