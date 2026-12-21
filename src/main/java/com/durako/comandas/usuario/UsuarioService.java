package com.durako.comandas.usuario;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final SesionesService sesiones;

    @Transactional(readOnly = true)
    public List<Usuario> listar() {
        return usuarioRepository.findAll(Sort.by("rol", "nombre"));
    }

    public void crear(UsuarioForm form) {
        String username = form.getUsername().trim().toLowerCase();
        if (usuarioRepository.findByUsername(username).isPresent()) {
            throw new IllegalArgumentException("Ya existe un usuario llamado \"" + username + "\".");
        }
        Usuario u = new Usuario();
        u.setNombre(form.getNombre().trim());
        u.setUsername(username);
        u.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        u.setRol(form.getRol());
        u.setActivo(true);
        usuarioRepository.save(u);
    }

    /** Activa o desactiva un usuario. Nadie se desactiva a sí mismo ni deja el sistema sin admin. */
    public Usuario cambiarActivo(Integer id, String usernameActual) {
        Usuario u = buscar(id);
        if (u.getUsername().equals(usernameActual)) {
            throw new IllegalArgumentException("No puedes desactivar tu propio usuario.");
        }
        if (u.getActivo() && u.getRol() == Rol.ADMIN && usuarioRepository.countByRolAndActivoTrue(Rol.ADMIN) <= 1) {
            throw new IllegalArgumentException("Tiene que quedar al menos un administrador activo.");
        }
        u.setActivo(!u.getActivo());
        if (!u.getActivo()) sesiones.cerrar(u.getUsername());
        return u;
    }

    /** Cambia el nombre o el rol. Si cambia el rol, la persona vuelve a entrar con sus nuevos permisos. */
    public Usuario editar(Integer id, String nombre, Rol rol, String usernameActual) {
        Usuario u = buscar(id);
        String n = nombre == null ? "" : nombre.trim().replaceAll("\\s+", " ");
        if (n.isEmpty() || n.length() > 80) throw new IllegalArgumentException("Escribe el nombre (máximo 80 caracteres).");
        if (rol == null) throw new IllegalArgumentException("Elige qué hace.");
        if (rol != u.getRol()) {
            if (u.getUsername().equals(usernameActual)) {
                throw new IllegalArgumentException("No puedes cambiar tu propio rol. Pídeselo a otro administrador.");
            }
            if (u.getRol() == Rol.ADMIN && u.getActivo() && usuarioRepository.countByRolAndActivoTrue(Rol.ADMIN) <= 1) {
                throw new IllegalArgumentException("Tiene que quedar al menos un administrador activo.");
            }
        }
        boolean cambioRol = rol != u.getRol();
        u.setNombre(n);
        u.setRol(rol);
        if (cambioRol) sesiones.cerrar(u.getUsername());
        return u;
    }

    public Usuario cambiarPassword(Integer id, String nueva) {
        validarPassword(nueva);
        Usuario u = buscar(id);
        u.setPasswordHash(passwordEncoder.encode(nueva));
        sesiones.cerrar(u.getUsername());
        return u;
    }

    /** Cada persona cambia su propia contraseña sabiendo la actual. Sus otras sesiones se cierran. */
    public void cambiarPasswordPropia(String username, String actual, String nueva, String confirmar, String sesionActual) {
        Usuario u = porUsername(username);
        if (actual == null || !passwordEncoder.matches(actual, u.getPasswordHash())) {
            throw new IllegalArgumentException("La contraseña actual no es correcta.");
        }
        validarPassword(nueva);
        if (!nueva.equals(confirmar)) throw new IllegalArgumentException("La nueva contraseña y su confirmación no coinciden.");
        if (passwordEncoder.matches(nueva, u.getPasswordHash())) {
            throw new IllegalArgumentException("La nueva contraseña debe ser distinta de la actual.");
        }
        u.setPasswordHash(passwordEncoder.encode(nueva));
        usuarioRepository.save(u);
        sesiones.cerrar(username, sesionActual);
    }

    private static void validarPassword(String nueva) {
        if (nueva == null || nueva.length() < 8 || nueva.length() > 72) {
            throw new IllegalArgumentException("La contraseña debe tener entre 8 y 72 caracteres.");
        }
    }

    @Transactional(readOnly = true)
    public Usuario porUsername(String username) {
        return usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));
    }

    private Usuario buscar(Integer id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("El usuario no existe."));
    }
}
