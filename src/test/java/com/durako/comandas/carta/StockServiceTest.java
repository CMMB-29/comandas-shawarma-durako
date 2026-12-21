package com.durako.comandas.carta;

import com.durako.comandas.pedido.*;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StockServiceTest {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    ApplicationEventPublisher eventos = mock(ApplicationEventPublisher.class);
    StockService servicio = new StockService(jdbc, eventos);
    Integer disponibles = 10;
    Pedido pedido;
    Producto bebida;
    @BeforeEach void preparar() throws Exception {
        bebida = new Producto(); bebida.setId(1); bebida.setTipo(TipoProducto.BEBIDA); bebida.setStock(10);
        bebida.setDisponible(true); bebida.setActivo(true); bebida.setNombre("Bebida"); bebida.setPrecio(new BigDecimal("4.00"));
        pedido = new Pedido(); pedido.setId(1);
        when(jdbc.query(anyString(), any(RowMapper.class), eq(1))).thenAnswer(inv -> {
            var rs = mock(ResultSet.class); when(rs.getString("nombre")).thenReturn("Bebida"); when(rs.getString("tipo")).thenReturn("BEBIDA");
            when(rs.getBoolean("activo")).thenReturn(true); when(rs.getBoolean("disponible")).thenReturn(true);
            when(rs.getBigDecimal("precio")).thenReturn(new BigDecimal("4.00"));
            when(rs.getObject("stock", Integer.class)).thenReturn(disponibles);
            when(rs.getInt("stock_minimo")).thenReturn(2); when(rs.getLong("stock_revision")).thenReturn(3L);
            RowMapper<?> mapper = inv.getArgument(1); return List.of(mapper.mapRow(rs, 0));
        });
    }
    PedidoDetalle linea(int cantidad, int descontado) {
        var d = new PedidoDetalle(); d.setProducto(bebida); d.setTipo(TipoProducto.BEBIDA); d.setCantidad(cantidad); d.setStockDescontado(descontado); pedido.agregar(d); return d;
    }
    @Test void descuentaLaSumaDeVariasLineasDeLaMismaBebida() {
        disponibles = 2; var a = linea(1, 0); var b = linea(1, 0);
        servicio.sincronizar(pedido, List.of(), "Venta");
        assertEquals(1, a.getStockDescontado()); assertEquals(1, b.getStockDescontado());
        verify(jdbc).update("update producto set stock = ?, stock_revision = stock_revision + 1 where id = ?", 0, 1);
        verify(eventos).publishEvent(any(CambioStockEvent.class));
    }
    @Test void reservaPorcionesPorUnidadYConservaLasReservasAlEditar() throws Exception {
        Producto huevo = new Producto();
        huevo.setId(2);
        huevo.setTipo(TipoProducto.ADICIONAL);
        var rs = mock(ResultSet.class);
        when(rs.getString("nombre")).thenReturn("Huevo");
        when(rs.getString("tipo")).thenReturn("ADICIONAL");
        when(rs.getBoolean("activo")).thenReturn(true);
        when(rs.getBoolean("disponible")).thenReturn(true);
        when(rs.getBigDecimal("precio")).thenReturn(BigDecimal.ONE);
        when(rs.getObject("stock", Integer.class)).thenReturn(2, 0);
        when(jdbc.query(anyString(), any(RowMapper.class), eq(2))).thenAnswer(inv -> {
            RowMapper<?> mapper = inv.getArgument(1);
            return List.of(mapper.mapRow(rs, 0));
        });
        PedidoDetalle shawarma = linea(2, 0);
        shawarma.setTipo(TipoProducto.SHAWARMA);
        DetalleExtra extra = new DetalleExtra();
        extra.setProducto(huevo);
        shawarma.agregar(extra);
        servicio.sincronizar(pedido, List.of(), "Venta");
        assertEquals(2, shawarma.getStockDescontado());
        assertEquals(2, extra.getStockDescontado());
        var antes = servicio.capturar(pedido);
        shawarma.getExtras().clear();
        servicio.sincronizar(pedido, antes, "Retirar huevo");
        assertEquals(0, extra.getStockDescontado());
        assertEquals(2, shawarma.getStockDescontado());
        verify(jdbc).update("update producto set stock = ?, stock_revision = stock_revision + 1 where id = ?", 2, 2);
    }

    @Test void noPermiteSuperarElStockRepartiendoLaCantidadEnVariasLineas() {
        disponibles = 3; var a = linea(2, 0); linea(2, 0);
        assertThrows(IllegalArgumentException.class, () -> servicio.sincronizar(pedido, List.of(), "Venta"));
        assertEquals(0, a.getStockDescontado()); verifyNoInteractions(eventos);
    }
    @Test void soloDescuentaElIncrementoAlCorregirUnPedido() {
        var d = linea(2, 2); var antes = servicio.capturar(pedido); d.setCantidad(3);
        servicio.sincronizar(pedido, antes, "Corrección");
        assertEquals(3, d.getStockDescontado());
        verify(jdbc).update("update producto set stock = ?, stock_revision = stock_revision + 1 where id = ?", 9, 1);
    }
    @Test void noReponeUnidadesHistoricasQueNuncaSeDescontaron() {
        var d = linea(3, 2); var antes = servicio.capturar(pedido); d.setCantidad(1);
        servicio.sincronizar(pedido, antes, "Reducir");
        assertEquals(0, d.getStockDescontado());
        verify(jdbc).update("update producto set stock = ?, stock_revision = stock_revision + 1 where id = ?", 12, 1);
    }
    @Test void retirarLaLineaDevuelveSuReserva() {
        var d = linea(2, 2); var antes = servicio.capturar(pedido); pedido.getDetalles().clear();
        servicio.sincronizar(pedido, antes, "Retirar");
        assertEquals(0, d.getStockDescontado());
        verify(jdbc).update("update producto set stock = ?, stock_revision = stock_revision + 1 where id = ?", 12, 1);
    }
    @Test void bebidasSinConteoInicialConservanElFuncionamientoAnterior() {
        disponibles = null; var d = linea(1, 0);
        servicio.sincronizar(pedido, List.of(), "Venta anterior al conteo");
        assertEquals(0, d.getStockDescontado()); verifyNoInteractions(eventos);
    }
    @Test void rechazaConteosTomadosAntesDeUnaVenta() {
        assertThrows(IllegalArgumentException.class, () -> servicio.gestionar(1, "AJUSTAR", 10, 2, 2L, "Conteo físico"));
        verifyNoInteractions(eventos);
    }
    @Test void reposicionSumaUnidadesSinSobrescribirElMinimoVigente() {
        servicio.gestionar(1, "REPONER", 5, 9, 0L, "Compra del día");
        verify(jdbc).update("update producto set stock = ?, stock_minimo = ?, stock_revision = stock_revision + 1, disponible = ? where id = ?", 15, 2, true, 1);
    }
    @Test void sinUnidadesUnaBebidaNoSePuedeVenderAunqueEsteActivada() {
        bebida.setStock(0); assertFalse(bebida.getDisponible()); assertTrue(bebida.isStockBajo());
        bebida.setStock(3); assertTrue(bebida.getDisponible());
    }
}
