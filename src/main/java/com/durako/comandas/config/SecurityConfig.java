package com.durako.comandas.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.session.HttpSessionEventPublisher;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, IntentosLogin intentos, SessionRegistry sesiones) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/css/**", "/js/**", "/img/**", "/manifest.json", "/sw.js",
                                 "/offline.html", "/salud", "/error").permitAll()
                // Mi cuenta: cualquier persona con sesión cambia su propia contraseña
                .requestMatchers("/cuenta", "/cuenta/password").authenticated()
                .requestMatchers("/caja/cierre/ticket", "/caja/cierre/apertura").hasAnyRole("CAJA", "ADMIN")
                .requestMatchers("/admin/carta/*/stock").hasRole("ADMIN")
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .requestMatchers("/cocina/pedido/*/confirmar-cambio").hasAnyRole("COCINA", "ADMIN")
                .requestMatchers("/cocina/**").hasAnyRole("COCINA", "ADMIN")
                .requestMatchers("/caja/pedido/*/editar", "/caja/pedido/*/nota", "/caja/pedido/*/devolucion",
                                 "/caja/pedido/*/descuento", "/caja/pedido/*/en-camino").hasAnyRole("CAJA", "ADMIN")
                .requestMatchers("/caja/bebidas/stock", "/caja/carta/stock", "/caja/cliente").hasAnyRole("CAJA", "ADMIN")
                .requestMatchers("/mozo", "/mozo/", "/mozo/pedido", "/mozo/pedidos", "/mozo/pedidos/lista", "/mozo/bebidas/stock", "/mozo/carta/stock",
                                 "/mozo/cliente", "/mozo/pedido/*", "/mozo/pedido/*/cobrar", "/mozo/pedido/*/entregar").hasRole("MOZO")
                .requestMatchers("/mozo/**").denyAll()
                .requestMatchers("/caja/**").hasAnyRole("CAJA", "ADMIN")
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/login")
                .successHandler((request, response, authentication) -> {
                    intentos.exito(authentication.getName());
                    response.sendRedirect(destinoSegunRol(authentication));
                })
                .failureHandler((request, response, exception) -> {
                    if (exception instanceof LockedException) {
                        response.sendRedirect("/login?bloqueado");
                        return;
                    }
                    boolean bloqueado = intentos.fallo(request.getParameter("username"));
                    response.sendRedirect(bloqueado ? "/login?bloqueado" : "/login?error");
                })
                .permitAll()
            )
            // Se registran las sesiones para poder cerrarlas al desactivar a alguien o cambiarle la clave o el rol
            .sessionManagement(s -> s.sessionConcurrency(c -> c
                .maximumSessions(-1)
                .sessionRegistry(sesiones)
                .expiredUrl("/login?expirada")))
            .logout(logout -> logout
                .logoutSuccessUrl("/login?salio")
                .permitAll()
            );

        return http.build();
    }

    /** Después del login, cada uno va a su pantalla. */
    public static String destinoSegunRol(Authentication authentication) {
        // Busca el permiso que empieza con "ROLE_" (Spring Security 7 agrega otros, como FACTOR_PASSWORD)
        String rol = authentication.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .filter(a -> a.startsWith("ROLE_"))
                .findFirst()
                .orElse("");
        return switch (rol) {
            case "ROLE_ADMIN"  -> "/admin/dashboard";
            case "ROLE_COCINA" -> "/cocina";
            case "ROLE_CAJA"   -> "/caja";
            case "ROLE_MOZO"   -> "/mozo";
            default            -> "/login?error";
        };
    }

    @Bean
    public SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    /** Avisa al registro cuando una sesión termina (para no acumular sesiones vencidas). */
    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
