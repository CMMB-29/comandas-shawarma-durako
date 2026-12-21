package com.durako.comandas.usuario;

import com.durako.comandas.config.IntentosLogin;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Locale;

/**
 * Spring Security llama a esta clase cuando alguien intenta iniciar sesión.
 * Busca el usuario en la BD y le dice a Spring su contraseña encriptada, su rol
 * y si está bloqueado por muchos intentos fallidos.
 */
@Service
@RequiredArgsConstructor
public class UsuarioDetailsService implements UserDetailsService {

    private final UsuarioRepository usuarioRepository;
    private final IntentosLogin intentos;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String limpio = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        Usuario usuario = usuarioRepository.findByUsername(limpio)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado"));

        return User.withUsername(usuario.getUsername())
                .password(usuario.getPasswordHash())
                .roles(usuario.getRol().name())
                .disabled(!usuario.getActivo())
                .accountLocked(intentos.estaBloqueado(limpio))
                .build();
    }
}
