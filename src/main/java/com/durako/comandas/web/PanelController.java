package com.durako.comandas.web;

import com.durako.comandas.config.SecurityConfig;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PanelController {

    @GetMapping("/login")
    public String login(Authentication auth) {
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            return "redirect:" + SecurityConfig.destinoSegunRol(auth);
        }
        return "login";
    }

    /** La raíz manda a cada uno a su pantalla. */
    @GetMapping("/")
    public String inicio(Authentication auth) {
        return "redirect:" + SecurityConfig.destinoSegunRol(auth);
    }
}
