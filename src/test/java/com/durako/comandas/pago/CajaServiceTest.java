package com.durako.comandas.pago;
import com.durako.comandas.pedido.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CajaServiceTest {
    PedidoService pedidos = mock(PedidoService.class);
    PagoRepository pagos = mock(PagoRepository.class);
    HistorialService historial = mock(HistorialService.class);
    CajaService caja = new CajaService(pedidos, pagos, historial);
    Pedido pedido;
    @BeforeEach void preparar() {
        pedido = new Pedido(); pedido.setId(1); pedido.setNumero(1);
        pedido.setTotal(new BigDecimal("30.00")); pedido.setPagado(false); pedido.setEstado(EstadoPedido.LISTO);
        when(pedidos.buscar(1)).thenReturn(pedido);
        when(pagos.sumarPagado(1)).thenReturn(BigDecimal.ZERO);
        when(historial.pendiente(1)).thenReturn(BigDecimal.ZERO);
    }
    @Test void pagoParcialNoCierraLaCuenta() {
        var r = caja.cobrar(1, MetodoPago.YAPE, new BigDecimal("10"), null);
        assertFalse(r.pagado());
        verify(pedidos, never()).marcarPagado(any(), anyBoolean());
        var pago = ArgumentCaptor.forClass(Pago.class); verify(pagos).saveAndFlush(pago.capture());
        assertEquals(new BigDecimal("10.00"), pago.getValue().getMonto());
        verify(historial).registrar(eq(1), eq("COBRO"), anyString());
    }
    @Test void cobraSoloElSaldoPendienteYCalculaVuelto() {
        when(pagos.sumarPagado(1)).thenReturn(new BigDecimal("10.00"));
        var r = caja.cobrar(1, MetodoPago.EFECTIVO, null, new BigDecimal("50"));
        assertTrue(r.pagado()); assertEquals(new BigDecimal("30.00"), r.vuelto());
        verify(pedidos).marcarPagado(pedido, true);
    }
    @Test void rechazaEfectivoInsuficienteSinRegistrarPago() {
        assertThrows(IllegalArgumentException.class, () -> caja.cobrar(1, MetodoPago.EFECTIVO, null, new BigDecimal("5")));
        verify(pagos, never()).saveAndFlush(any());
    }
    @Test void noCobraPedidosAnulados() {
        pedido.setEstado(EstadoPedido.ANULADO);
        assertThrows(IllegalArgumentException.class, () -> caja.cobrar(1, MetodoPago.YAPE, null, null));
        verifyNoInteractions(pagos);
    }
    @Test void saldoCubiertoNoGeneraOtroPago() {
        when(pagos.sumarPagado(1)).thenReturn(new BigDecimal("30.00"));
        assertTrue(caja.cobrar(1, MetodoPago.YAPE, null, null).pagado());
        verify(pagos, never()).saveAndFlush(any());
    }
}
