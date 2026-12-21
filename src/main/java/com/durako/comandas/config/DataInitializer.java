package com.durako.comandas.config;

import com.durako.comandas.usuario.Rol;
import com.durako.comandas.usuario.Usuario;
import com.durako.comandas.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/**
 * Al arrancar, si no hay ningún usuario, crea el administrador.
 * Usuario: ADMIN_USER (por defecto "admin"). Contraseña: ADMIN_PASSWORD.
 * Si no se definió ADMIN_PASSWORD, se inventa una al azar y se muestra UNA vez en el registro (log).
 * Ya no hay contraseñas fijas en el código.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private static final String LETRAS = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${ADMIN_USER:admin}")
    private String adminUser;

    @Value("${ADMIN_PASSWORD:}")
    private String adminPassword;

    @Override
    public void run(String... args) {
        if (usuarioRepository.count() > 0) {
            return;
        }
        String password = adminPassword == null ? "" : adminPassword.trim();
        boolean inventada = password.length() < 8;
        if (inventada) {
            SecureRandom azar = new SecureRandom();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 14; i++) sb.append(LETRAS.charAt(azar.nextInt(LETRAS.length())));
            password = sb.toString();
        }

        Usuario admin = new Usuario();
        admin.setNombre("Administrador");
        admin.setUsername(adminUser.trim().toLowerCase());
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setRol(Rol.ADMIN);
        admin.setActivo(true);
        usuarioRepository.save(admin);

        if (inventada) {
            log.warn("=====================================================");
            log.warn(" Usuario administrador creado: {}", admin.getUsername());
            log.warn(" Contraseña temporal: {}", password);
            log.warn(" Entra y cámbiala en Admin > Usuarios. No se volverá a mostrar.");
            log.warn("=====================================================");
        } else {
            log.info("Usuario administrador creado: {}", admin.getUsername());
        }
    }
}
