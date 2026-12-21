package com.durako.comandas.pedido;

import com.durako.comandas.ajustes.AjustesService;
import com.durako.comandas.ajustes.Autorizacion;
import com.durako.comandas.ajustes.AutorizacionRequerida;
import com.durako.comandas.ajustes.AutorizacionService;
import com.durako.comandas.carta.*;
import com.durako.comandas.config.IntentosLogin;
import com.durako.comandas.pago.HistorialService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Anulaciones, descuentos y devoluciones: lo que mueve dinero hacia atrás necesita autorización. */
class ControlDineroTest {
    PedidoRepository pedidos = mock(PedidoRepository.class);
    HistorialService historial = mock(HistorialService.class);
    AjustesService ajustes = mock(AjustesService.class);
    BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    AutorizacionService autorizacion = new AutorizacionService(ajustes, encoder, new IntentosLogin());
    PedidoService servicio = new PedidoService(pedidos, mock(PedidoDetalleRepository.class), mock(ProductoRepository.class),
        mock(ApplicationEventPublisher.class), historial, mock(StockService.class), mock(NumeracionPedidoService.class), autorizacion);
    Pedido p;

    @BeforeEach void preparar() {
        p = new Pedido(); p.setId(1); p.setNumero(7); p.setTipo(TipoPedido.LLEVAR); p.setEstado(EstadoPedido.LISTO);
        p.setCostoDelivery(BigDecimal.ZERO.setScale(2)); p.setSubtotal(new BigDecimal("30.00")); p.setTotal(new BigDecimal("30.00"));
        p.setPagado(true);
        PedidoDetalle d = new PedidoDetalle(); d.setId(1); d.setNombre("Clásico"); d.setTipo(TipoProducto.SHAWARMA);
        d.setCantidad(2); d.setPrecioUnitario(new BigDecimal("15.00")); d.setSubtotal(new BigDecimal("30.00")); d.setHecho(true);
        p.agregar(d);
        when(pedidos.buscarBloqueando(1)).thenReturn(Optional.of(p));
        when(ajustes.getPinHash()).thenReturn(encoder.encode("4321"));
    }

    @Test void anularUnPedidoCobradoSinPinPideAutorizacion() {
        when(historial.netoPagado(1)).thenReturn(new BigDecimal("30.00"));
        assertThrows(AutorizacionRequerida.class, () -> servicio.anular(1, "Se fue", Autorizacion.sinPin()));
        assertEquals(EstadoPedido.LISTO, p.getEstado());
    }

    @Test void unPinEquivocadoNoAnula() {
        when(historial.netoPagado(1)).thenReturn(new BigDecimal("30.00"));
        var e = assertThrows(AutorizacionRequerida.class, () -> servicio.anular(1, "Se fue", new Autorizacion(false, "1111")));
        assertTrue(e.getMessage().startsWith("PIN incorrecto"));
        assertEquals(EstadoPedido.LISTO, p.getEstado());
    }

    @Test void conElPinCorrectoAnulaYRegistraQuienAutorizo() {
        when(historial.netoPagado(1)).thenReturn(new BigDecimal("30.00"));
        servicio.anular(1, "Se fue", new Autorizacion(false, "4321"));
        assertEquals(EstadoPedido.ANULADO, p.getEstado());
        assertEquals("PIN de supervisor", p.getAutorizadoPor());
        assertNotNull(p.getAnuladoEn());
        verify(historial).prepararDevoluciones(1);
    }

    @Test void unPedidoSinCobrarSeAnulaSinPin() {
        when(historial.netoPagado(1)).thenReturn(BigDecimal.ZERO);
        servicio.anular(1, "Se fue", Autorizacion.sinPin());
        assertEquals(EstadoPedido.ANULADO, p.getEstado());
        assertNull(p.getAutorizadoPor());
    }

    @Test void sinPinConfiguradoSoloElAdministradorAnulaCobrados() {
        when(ajustes.getPinHash()).thenReturn(null);
        when(historial.netoPagado(1)).thenReturn(new BigDecimal("30.00"));
        var e = assertThrows(IllegalArgumentException.class, () -> servicio.anular(1, "Se fue", new Autorizacion(false, "4321")));
        assertFalse(e instanceof AutorizacionRequerida);
        servicio.anular(1, "Se fue", Autorizacion.deAdmin());
        assertEquals(EstadoPedido.ANULADO, p.getEstado());
    }

    @Test void unDescuentoQueDevuelveDineroPideElPin() {
        when(historial.netoPagado(1)).thenReturn(new BigDecimal("30.00"));
        when(historial.pendiente(1)).thenReturn(BigDecimal.ZERO, new BigDecimal("3.00"));
        assertThrows(AutorizacionRequerida.class, () -> servicio.fijarDescuento(1,
            new Descuento(Descuento.Tipo.PORCENTAJE, BigDecimal.TEN, "Reclamo"), Autorizacion.sinPin()));
    }

    @Test void unDescuentoAntesDeCobrarNoPideNadaYRebajaElTotal() {
        p.setPagado(false);
        when(historial.netoPagado(1)).thenReturn(BigDecimal.ZERO);
        when(historial.pendiente(1)).thenReturn(BigDecimal.ZERO);
        servicio.fijarDescuento(1, new Descuento(Descuento.Tipo.PORCENTAJE, BigDecimal.TEN, "Cliente frecuente"), Autorizacion.sinPin());
        assertEquals(new BigDecimal("3.00"), p.getDescuento());
        assertEquals(new BigDecimal("27.00"), p.getTotal());
        assertFalse(p.isCortesia());
    }

    @Test void elDescuentoNoPuedeSuperarLoPedidoNiQuedarSinMotivo() {
        when(historial.pendiente(1)).thenReturn(BigDecimal.ZERO);
        assertThrows(IllegalArgumentException.class, () -> servicio.fijarDescuento(1,
            new Descuento(Descuento.Tipo.MONTO, new BigDecimal("31"), "Mucho"), Autorizacion.deAdmin()));
        assertThrows(IllegalArgumentException.class, () -> servicio.fijarDescuento(1,
            new Descuento(Descuento.Tipo.MONTO, new BigDecimal("5"), " "), Autorizacion.deAdmin()));
    }

    @Test void elTelefonoSeGuardaSoloConNumeros() {
        assertEquals("987654321", PedidoService.telefono("987 654-321"));
        assertEquals("+51987654321", PedidoService.telefono("+51 (987) 654 321"));
        assertThrows(IllegalArgumentException.class, () -> PedidoService.telefono("abc"));
    }

    @Test void elDescuentoNuncaRebajaElDelivery() {
        assertEquals(new BigDecimal("5.00"), Calculo.total(new BigDecimal("20.00"), new BigDecimal("5.00"), TipoPedido.DELIVERY, new BigDecimal("50")));
        assertEquals(new BigDecimal("3.50"), Calculo.porcentaje(new BigDecimal("35.00"), BigDecimal.TEN));
        assertEquals(new BigDecimal("0.00"), Calculo.descuentoAplicable(new BigDecimal("10.00"), null));
    }
}
