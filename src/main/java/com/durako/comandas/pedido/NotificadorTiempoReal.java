package com.durako.comandas.pedido;

import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Avisa por WebSocket a todas las pantallas abiertas que algo cambió.
 * Se envía DESPUÉS de guardar en la BD, para que las pantallas lean datos ya guardados.
 */
@Component
@RequiredArgsConstructor
public class NotificadorTiempoReal {

    private final SimpMessagingTemplate messaging;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alCambiarStock(com.durako.comandas.carta.CambioStockEvent evento) {
        messaging.convertAndSend("/topic/carta", "stock");
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alCambiarPedido(CambioPedidoEvent evento) {
        if (evento.username() != null) {
            messaging.convertAndSendToUser(evento.username(), "/queue/pedidos", evento.tipo().name() + ":" + evento.pedidoId() + ":" + evento.numero());
        }
        // Caja: "LISTO:15:7" -> tipo, id del pedido, número del día
        messaging.convertAndSend("/topic/pedidos", evento.tipo().name() + ":" + evento.pedidoId() + ":" + evento.numero());
        messaging.convertAndSend("/topic/cocina", evento.tipo() == CambioPedidoEvent.Tipo.EDICION ? "edicion:" + evento.numero() : (evento.tipo() == CambioPedidoEvent.Tipo.NUEVO ? "nuevo" : "cambio"));
    }
}
