package com.durako.comandas.config;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;

class PermisosCanalesTest {
    PermisosCanales permisos = new PermisosCanales();
    Message<byte[]> mensaje(String rol, StompCommand comando, String destino) {
        var a = StompHeaderAccessor.create(comando); a.setDestination(destino);
        a.setUser(new UsernamePasswordAuthenticationToken("persona", "", List.of(new SimpleGrantedAuthority("ROLE_" + rol))));
        return MessageBuilder.createMessage(new byte[0], a.getMessageHeaders());
    }
    @Test void mozoRecibeSoloSuCanalPrivadoYLaDisponibilidad() {
        var m = mensaje("MOZO", StompCommand.SUBSCRIBE, "/user/queue/pedidos");
        assertSame(m, permisos.preSend(m, null));
        assertNotNull(permisos.preSend(mensaje("MOZO", StompCommand.SUBSCRIBE, "/topic/carta"), null));
    }
    @Test void mozoNoEscuchaPedidosGlobalesNiColasDeOtraSesion() {
        for (String destino : List.of("/topic/pedidos", "/topic/cocina", "/queue/pedidos-userOtraSesion"))
            assertThrows(AccessDeniedException.class, () -> permisos.preSend(mensaje("MOZO", StompCommand.SUBSCRIBE, destino), null));
    }
    @Test void elNavegadorNoPuedeInventarAvisosDePedidos() {
        assertThrows(AccessDeniedException.class, () -> permisos.preSend(mensaje("MOZO", StompCommand.SEND, "/topic/pedidos"), null));
    }
    @Test void cajaYCocinaConservanSusCanales() {
        assertNotNull(permisos.preSend(mensaje("CAJA", StompCommand.SUBSCRIBE, "/topic/pedidos"), null));
        assertNotNull(permisos.preSend(mensaje("COCINA", StompCommand.SUBSCRIBE, "/topic/cocina"), null));
        assertThrows(AccessDeniedException.class, () -> permisos.preSend(mensaje("COCINA", StompCommand.SUBSCRIBE, "/topic/pedidos"), null));
    }
    @Test void elLoginDelMozoLoLlevaASuPantalla() {
        var auth = new UsernamePasswordAuthenticationToken("mozo", "", List.of(new SimpleGrantedAuthority("FACTOR_PASSWORD"), new SimpleGrantedAuthority("ROLE_MOZO")));
        assertEquals("/mozo", SecurityConfig.destinoSegunRol(auth));
    }
}
