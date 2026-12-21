package com.durako.comandas.web;

import com.durako.comandas.usuario.UsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Mi cuenta: cada persona ve sus datos y cambia su propia contraseña. */
@Controller
@RequestMapping("/cuenta")
@RequiredArgsConstructor
public class CuentaController {

    private final UsuarioService usuarios;

    @GetMapping
    public String cuenta(Model model, Authentication auth) {
        model.addAttribute("u", usuarios.porUsername(auth.getName()));
        return "cuenta";
    }

    @PostMapping("/password")
    public String password(@RequestParam(required = false) String actual, @RequestParam(required = false) String nueva,
                           @RequestParam(required = false) String confirmar, Authentication auth,
                           HttpServletRequest req, RedirectAttributes flash) {
        try {
            var sesion = req.getSession(false);
            usuarios.cambiarPasswordPropia(auth.getName(), actual, nueva, confirmar, sesion == null ? null : sesion.getId());
            flash.addFlashAttribute("ok", "Contraseña cambiada. Se cerró tu sesión en los demás equipos.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/cuenta";
    }
}
