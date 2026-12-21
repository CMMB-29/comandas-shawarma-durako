package com.durako.comandas.config;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;

/** Las notificaciones de mozos son privadas; el navegador solo puede suscribirse a sus canales permitidos. */
public class PermisosCanales implements ChannelInterceptor {
    @Override
    public Message<?> preSend(Message<?> mensaje, MessageChannel canal) {
        var a = MessageHeaderAccessor.getAccessor(mensaje, StompHeaderAccessor.class);
        if (a == null) return mensaje;
        if (a.getCommand() == StompCommand.SEND) throw new AccessDeniedException("Las notificaciones se publican desde el servidor.");
        if (a.getCommand() != StompCommand.SUBSCRIBE) return mensaje;
        if (!(a.getUser() instanceof Authentication auth)) throw new AccessDeniedException("Inicia sesión para recibir notificaciones.");
        String destino = a.getDestination();
        boolean admin = rol(auth, "ADMIN"), caja = rol(auth, "CAJA"), mozo = rol(auth, "MOZO"), cocina = rol(auth, "COCINA");
        boolean permitido = "/topic/pedidos".equals(destino) && (admin || caja)
            || "/topic/cocina".equals(destino) && (admin || cocina)
            || "/topic/carta".equals(destino) && (admin || caja || mozo)
            || "/user/queue/pedidos".equals(destino) && (admin || caja || mozo || cocina);
        if (!permitido) throw new AccessDeniedException("No tienes acceso a ese canal de notificaciones.");
        return mensaje;
    }
    private static boolean rol(Authentication auth, String rol) {
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + rol));
    }
}
