package com.durako.comandas.web;

import com.durako.comandas.usuario.Rol;
import com.durako.comandas.usuario.Usuario;
import com.durako.comandas.usuario.UsuarioForm;
import com.durako.comandas.usuario.UsuarioService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/usuarios")
@RequiredArgsConstructor
public class UsuarioController {

    private final UsuarioService usuarioService;

    @GetMapping
    public String usuarios(Model model) {
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new UsuarioForm());
        }
        model.addAttribute("usuarios", usuarioService.listar());
        model.addAttribute("roles", Rol.values());
        return "admin/usuarios";
    }

    @PostMapping
    public String crear(@Valid @ModelAttribute("form") UsuarioForm form, BindingResult result,
                        Model model, RedirectAttributes flash) {
        if (!result.hasErrors()) {
            try {
                usuarioService.crear(form);
                flash.addFlashAttribute("ok", "Usuario \"" + form.getUsername().trim().toLowerCase() + "\" creado.");
                return "redirect:/admin/usuarios";
            } catch (IllegalArgumentException e) {
                result.rejectValue("username", "duplicado", e.getMessage());
            }
        }
        // Si hay errores, vuelve a mostrar la página con lo que escribió
        model.addAttribute("usuarios", usuarioService.listar());
        model.addAttribute("roles", Rol.values());
        return "admin/usuarios";
    }

    @PostMapping("/{id}/activo")
    public String cambiarActivo(@PathVariable Integer id, Authentication auth, RedirectAttributes flash) {
        try {
            Usuario u = usuarioService.cambiarActivo(id, auth.getName());
            flash.addFlashAttribute("ok", "Usuario \"" + u.getUsername() + "\" "
                    + (u.getActivo() ? "activado." : "desactivado. Ya no puede usar el sistema."));
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/usuarios";
    }

    @PostMapping("/{id}/editar")
    public String editar(@PathVariable Integer id, @RequestParam(required = false) String nombre,
                         @RequestParam(required = false) Rol rol, Authentication auth, RedirectAttributes flash) {
        try {
            Usuario u = usuarioService.editar(id, nombre, rol, auth.getName());
            flash.addFlashAttribute("ok", "Datos de \"" + u.getUsername() + "\" guardados.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/usuarios";
    }

    @PostMapping("/{id}/password")
    public String cambiarPassword(@PathVariable Integer id, @RequestParam String password, RedirectAttributes flash) {
        try {
            Usuario u = usuarioService.cambiarPassword(id, password);
            flash.addFlashAttribute("ok", "Contraseña de \"" + u.getUsername() + "\" actualizada. Sus sesiones abiertas se cerraron.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/usuarios";
    }
}
