package com.durako.comandas.pedido;

import com.durako.comandas.ajustes.Autorizacion;
import com.durako.comandas.ajustes.AutorizacionService;
import com.durako.comandas.carta.*;
import com.durako.comandas.pago.HistorialService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EdicionPedidoTest {
    PedidoRepository pedidos = mock(PedidoRepository.class);
    PedidoDetalleRepository detalles = mock(PedidoDetalleRepository.class);
    ProductoRepository productos = mock(ProductoRepository.class);
    ApplicationEventPublisher eventos = mock(ApplicationEventPublisher.class);
    HistorialService historial = mock(HistorialService.class);
    PedidoService servicio = new PedidoService(pedidos, detalles, productos, eventos, historial, mock(StockService.class), mock(NumeracionPedidoService.class), mock(AutorizacionService.class));
    Pedido p;
    Producto shawarma;
    @BeforeEach void preparar() {
        p = new Pedido(); p.setId(1); p.setNumero(1); p.setTipo(TipoPedido.LLEVAR);
        p.setEstado(EstadoPedido.PREPARANDO); p.setCostoDelivery(new BigDecimal("0.00"));
        p.setSubtotal(new BigDecimal("30.00")); p.setTotal(new BigDecimal("30.00")); p.setPagado(false);
        shawarma = producto(1, TipoProducto.SHAWARMA, "15.00"); shawarma.setDescripcion("lechuga y tomate");
        p.agregar(linea(10, shawarma, true)); p.agregar(linea(11, shawarma, false));
        when(pedidos.buscarBloqueando(1)).thenReturn(Optional.of(p));
        when(historial.netoPagado(1)).thenReturn(BigDecimal.ZERO);
        when(historial.pendiente(1)).thenReturn(BigDecimal.ZERO);
    }
    Producto producto(int id, TipoProducto tipo, String precio) {
        Producto x = new Producto(); x.setId(id); x.setTipo(tipo); x.setNombre("Producto " + id);
        x.setPrecio(new BigDecimal(precio)); x.setDisponible(true); x.setActivo(true); return x;
    }
    PedidoDetalle linea(int id, Producto producto, boolean hecho) {
        PedidoDetalle d = new PedidoDetalle(); d.setId(id); d.setProducto(producto); d.setNombre(producto.getNombre());
        d.setTipo(producto.getTipo()); d.setCantidad(1); d.setPrecioUnitario(new BigDecimal("15.00"));
        d.setSubtotal(new BigDecimal("15.00")); d.setHecho(hecho); return d;
    }
    LineaNueva correccion(int cantidad, String nota) { return new LineaNueva(1, cantidad, List.of(), List.of(), List.of(), nota); }
    @Test void aumentarUnaLineaHechaLaDejaPendienteYConservaElPrecioOriginal() {
        shawarma.setPrecio(new BigDecimal("25.00"));
        servicio.editar(1, 0L, "CAMBIAR", 10, correccion(2, null), "Cliente pidió dos", Autorizacion.sinPin());
        assertEquals(new BigDecimal("45.00"), p.getTotal());
        assertFalse(p.getDetalles().getFirst().getHecho()); assertEquals(1, p.getRevision());
        verify(historial).ajustarDevoluciones(1, new BigDecimal("45.00"));
    }
    @Test void reducirCantidadMantieneLaPreparacionYaHecha() {
        var d = p.getDetalles().getFirst(); d.setCantidad(2); d.setSubtotal(new BigDecimal("30.00"));
        servicio.editar(1, 0L, "CAMBIAR", 10, correccion(1, null), "Reducir cantidad", Autorizacion.sinPin());
        assertTrue(d.getHecho()); assertEquals(new BigDecimal("30.00"), p.getTotal());
    }
    @Test void corregirNotaDeLineaHechaExigeRevisarSuPreparacion() {
        servicio.editar(1, 0L, "CAMBIAR", 10, correccion(1, "sin sal"), "Cambio del cliente", Autorizacion.sinPin());
        assertFalse(p.getDetalles().getFirst().getHecho()); assertEquals("sin sal", p.getDetalles().getFirst().getNota());
    }
    @Test void retirarUnaLineaNoDesmarcaLasOtras() {
        servicio.editar(1, 0L, "QUITAR", 11, null, "El cliente retiró uno", Autorizacion.sinPin());
        assertEquals(1, p.getDetalles().size()); assertTrue(p.getDetalles().getFirst().getHecho());
        assertEquals(EstadoPedido.LISTO, p.getEstado()); assertTrue(p.isCambioPendiente());
    }
    @Test void noPermiteRetirarLaUltimaLinea() {
        p.getDetalles().removeLast();
        assertThrows(IllegalArgumentException.class, () -> servicio.editar(1, 0L, "QUITAR", 10, null, "Retirar todo", Autorizacion.sinPin()));
        assertEquals(1, p.getDetalles().size());
    }
    @Test void noPermiteModificarUnPedidoCerrado() {
        p.setEstado(EstadoPedido.ENTREGADO);
        assertThrows(IllegalArgumentException.class, () -> servicio.editar(1, 0L, "QUITAR", 10, null, "Cambio tardío", Autorizacion.sinPin()));
    }
    @Test void rechazaPantallasConUnaRevisionAnterior() {
        p.setRevision(2);
        assertThrows(IllegalArgumentException.class, () -> servicio.editar(1, 1L, "QUITAR", 10, null, "Cambio atrasado", Autorizacion.sinPin()));
        verifyNoInteractions(historial);
    }
    @Test void rechazaLineasDeOtroPedido() {
        assertThrows(IllegalArgumentException.class, () -> servicio.editar(1, 0L, "QUITAR", 999, null, "Línea ajena", Autorizacion.sinPin()));
    }
    @Test void agregarShawarmaAUnPedidoListoLoRegresaACocina() {
        p.setEstado(EstadoPedido.LISTO); p.getDetalles().forEach(d -> d.setHecho(true));
        when(productos.findAllById(any())).thenReturn(List.of(shawarma));
        servicio.editar(1, 0L, "AGREGAR", null, correccion(1, null), "Agregar uno más", Autorizacion.sinPin());
        assertEquals(EstadoPedido.PREPARANDO, p.getEstado()); assertTrue(p.getDetalles().getFirst().getHecho());
        assertFalse(p.getDetalles().getLast().getHecho());
    }
    @Test void agregarBebidaNoReabreLaPreparacionTerminada() {
        Producto bebida = producto(2, TipoProducto.BEBIDA, "4.00");
        p.setEstado(EstadoPedido.LISTO); p.getDetalles().forEach(d -> d.setHecho(true));
        when(productos.findAllById(any())).thenReturn(List.of(bebida));
        servicio.editar(1, 0L, "AGREGAR", null, new LineaNueva(2, 1, List.of(), List.of(), List.of(), null), "Agregar bebida", Autorizacion.sinPin());
        assertEquals(EstadoPedido.LISTO, p.getEstado()); assertEquals(new BigDecimal("34.00"), p.getTotal());
    }
    @Test void unaDevolucionPendienteImpideDarLaCuentaPorCerrada() {
        when(historial.netoPagado(1)).thenReturn(new BigDecimal("30.00"));
        when(historial.pendiente(1)).thenReturn(new BigDecimal("15.00"));
        servicio.editar(1, 0L, "QUITAR", 11, null, "Retirar producto", Autorizacion.sinPin());
        assertFalse(p.getPagado());
    }
    @Test void cocinaNoPuedeMarcarListoUnaRevisionAntigua() {
        p.setRevision(2);
        assertThrows(IllegalArgumentException.class, () -> servicio.listo(1, 1L));
        assertEquals(EstadoPedido.PREPARANDO, p.getEstado());
    }
}
