package com.durako.comandas.web;

import com.durako.comandas.ajustes.AjustesService;
import com.durako.comandas.carta.CartaService;
import com.durako.comandas.pago.*;
import com.durako.comandas.pedido.*;
import com.durako.comandas.usuario.UsuarioService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CajaControllerTest {
    @Test void detalleConservaPagosYDevolucionesSinGenerarUnTicket() {
        var pedidos = mock(PedidoService.class); var caja = mock(CajaService.class); var historial = mock(HistorialService.class);
        var controlador = new CajaController(mock(CartaService.class), pedidos, caja, mock(UsuarioService.class),
            mock(AjustesService.class), mock(OperacionService.class), historial);
        // El detalle no genera ningún ticket: el ticket es una pantalla aparte que se abre a pedido
        when(pedidos.pedido(1)).thenReturn(new Pedido());
        when(caja.pagos(1)).thenReturn(List.of()); when(caja.saldo(any())).thenReturn(BigDecimal.ZERO);
        when(historial.netoPagado(1)).thenReturn(new BigDecimal("15.00"));
        when(historial.devoluciones(1)).thenReturn(List.of(Map.of("monto", new BigDecimal("15.00"))));
        var modelo = new ExtendedModelMap();
        assertEquals("caja/pedido", controlador.pedido(1, modelo));
        assertEquals(new BigDecimal("15.00"), modelo.get("pagadoNeto"));
        assertEquals(1, ((List<?>) modelo.get("devoluciones")).size());
    }
}
