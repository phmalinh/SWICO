package com.swico.swico.config;
import com.swico.swico.security.BotApiKeyAuthenticationFilter;
import com.swico.swico.security.CustomUserDetailsService;
import com.swico.swico.security.JwtAuthenticationFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.http.HttpStatus;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.beans.factory.annotation.Value;
@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final CustomUserDetailsService userDetailsService;
    @Value("${mes.bot.api-key:}")
    private String mesBotApiKey;
    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter, CustomUserDetailsService userDetailsService) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.userDetailsService = userDetailsService;
    }

    // @Bean
    // public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
    //     http.addFilterBefore(
    //         jwtAuthenticationFilter,
    //         UsernamePasswordAuthenticationFilter.class
    //     );

    //     http.addFilterAfter(
    //         new BotApiKeyAuthenticationFilter(mesBotApiKey),
    //         JwtAuthenticationFilter.class
    //     );
    //     http
    //         .csrf(AbstractHttpConfigurer::disable)
    //         .cors(cors -> cors.configurationSource(corsConfigurationSource()))
    //         .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
    //         .exceptionHandling(ex -> ex
    //             .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
    //         )
    //         .authorizeHttpRequests(auth -> auth
    //             .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
    //             .requestMatchers("/api/v1/auth/login").permitAll()
    //             .requestMatchers("/api/v1/auth/change-password").authenticated()
    //             .requestMatchers("/api/menu").permitAll()
    //             .requestMatchers(HttpMethod.POST, "/api/v1/production-reports/import").permitAll()
    //             .requestMatchers(HttpMethod.GET,
    //                     "/api/v1/production-reports",
    //                     "/api/v1/production-reports/today",
    //                     "/api/v1/production-reports/dashboard"
    //             ).permitAll()
    //             .requestMatchers("/api/v1/production-reports/**").authenticated()
    //             // Allow GET master-data endpoints to be called by frontend (operators/leaders need read access)
    //             .requestMatchers(HttpMethod.GET, "/api/v1/master-data/**").permitAll()
    //             .requestMatchers(HttpMethod.POST, "/api/v1/master-data/products/import-production-info").permitAll()
    //             // Keep write access restricted to managers and admins
    //             .requestMatchers(HttpMethod.POST, "/api/v1/master-data/**").hasAnyAuthority("ROLE_MANAGER", "ROLE_ADMIN")
    //             .requestMatchers(HttpMethod.PUT, "/api/v1/master-data/**").hasAnyAuthority("ROLE_MANAGER", "ROLE_ADMIN")
    //             .requestMatchers(HttpMethod.DELETE, "/api/v1/master-data/**").hasAnyAuthority("ROLE_MANAGER", "ROLE_ADMIN")
    //             .requestMatchers(HttpMethod.GET, "/api/v1/system/users/leaders").authenticated()
    //             .requestMatchers("/api/v1/system/**").hasAuthority("ROLE_ADMIN")
    //             .anyRequest().authenticated()
    //             .requestMatchers(
    //                 HttpMethod.GET,
    //                 "/api/v1/production-reports",
    //                 "/api/v1/production-reports/dashboard"
    //             ).authenticated()
    //         )
    //         .userDetailsService(userDetailsService)
    //         .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
    //     return http.build();
    // }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http)
            throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(cors ->
                cors.configurationSource(corsConfigurationSource())
            )
            .sessionManagement(session ->
                session.sessionCreationPolicy(
                    SessionCreationPolicy.STATELESS
                )
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(
                    new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)
                )
            )
            .authorizeHttpRequests(auth -> auth
                // CORS
                .requestMatchers(
                    HttpMethod.OPTIONS, "/**"
                ).permitAll()
                // Authentication
                .requestMatchers(
                    "/api/v1/auth/login"
                ).permitAll()
                .requestMatchers(
                    "/api/v1/auth/change-password"
                ).authenticated()
                .requestMatchers(
                    "/api/menu"
                ).permitAll()
                // Import production reports
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/production-reports/import"
                ).permitAll()
                // Production reports: JWT hoặc MES API Key
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/production-reports",
                    "/api/v1/production-reports/dashboard"
                ).authenticated()
                // Các API báo cáo còn lại
                .requestMatchers(
                    "/api/v1/production-reports/**"
                ).authenticated()
                // Master data
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/master-data/**"
                ).permitAll()
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/master-data/products/import-production-info"
                ).permitAll()
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/master-data/**"
                ).hasAnyAuthority(
                    "ROLE_MANAGER",
                    "ROLE_ADMIN"
                )
                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/v1/master-data/**"
                ).hasAnyAuthority(
                    "ROLE_MANAGER",
                    "ROLE_ADMIN"
                )
                .requestMatchers(
                    HttpMethod.DELETE,
                    "/api/v1/master-data/**"
                ).hasAnyAuthority(
                    "ROLE_MANAGER",
                    "ROLE_ADMIN"
                )
                // System management
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/system/users/leaders"
                ).authenticated()
                .requestMatchers(
                    "/api/v1/system/**"
                ).hasAuthority("ROLE_ADMIN")
                .anyRequest().authenticated()
            )
            .userDetailsService(userDetailsService)
            // JWT Authentication
            .addFilterBefore(
                jwtAuthenticationFilter,
                UsernamePasswordAuthenticationFilter.class
            )
            // Zalo Bot API Key Authentication
            .addFilterAfter(
                new BotApiKeyAuthenticationFilter(mesBotApiKey),
                JwtAuthenticationFilter.class
            );
        return http.build();
    }
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.addAllowedOriginPattern("*");
        configuration.addAllowedHeader("*");
        configuration.addAllowedMethod("*");
        configuration.setAllowCredentials(false);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }
    
}
