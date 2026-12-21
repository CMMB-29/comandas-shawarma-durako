package com.durako.comandas.reporte;

import com.durako.comandas.carta.TipoProducto;
import com.durako.comandas.pedido.Pedido;
import com.durako.comandas.pedido.PedidoDetalle;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TiempoProductoTest {

    LocalDateTime base = LocalDateTime.of(2026, 11, 21, 13, 0);

    private Pedido pedido(int esperaMin, Integer prepMin, String... productos) {
        Pedido p = new Pedido();
        p.setCreadoEn(base);
        p.setListoEn(base.plusMinutes(esperaMin));
        if (prepMin != null) p.setPreparandoEn(base.plusMinutes(esperaMin - prepMin));
        for (String n : productos) {
            PedidoDetalle d = new PedidoDetalle();
            d.setNombre(n);
            d.setTipo(n.startsWith("Inca") ? TipoProducto.BEBIDA : TipoProducto.SHAWARMA);
            d.setCantidad(1);
            p.getDetalles().add(d);
        }
        return p;
    }

    @Test void promediaPorProductoYOrdenaDelMasLento() {
        var lista = TiempoProducto.calcular(List.of(
                pedido(6, 4, "Clásico"),
                pedido(10, 6, "Clásico", "Mixto", "Inca Kola"),
                pedido(20, 15, "Mixto")), 15);
        assertEquals(2, lista.size(), "Las bebidas no cuentan");
        TiempoProducto mixto = lista.get(0);
        assertEquals("Mixto", mixto.getNombre());
        assertEquals(2, mixto.getPedidos());
        assertEquals(15, mixto.getPromedioMinutos());
        assertEquals(11, mixto.getPreparacionMinutos());   // (6 + 15) / 2 = 10.5
        assertEquals(20, mixto.getMaximoMinutos());
        assertEquals(1, mixto.getDemorados());
        assertEquals(50, mixto.getPorcentajeATiempo());
        TiempoProducto clasico = lista.get(1);
        assertEquals(8, clasico.getPromedioMinutos());
        assertEquals(100, clasico.getPorcentajeATiempo());
        assertEquals(53, clasico.porcentaje(mixto.getPromedioMinutos()));
    }

    @Test void ignoraLosPedidosQueNoSalieronDeLaCocina() {
        Pedido enCola = pedido(5, null, "Clásico");
        enCola.setListoEn(null);
        assertTrue(TiempoProducto.calcular(List.of(enCola), 15).isEmpty());
    }

    @Test void sinHoraDePreparacionLaPreparacionQuedaEnCero() {
        var t = TiempoProducto.calcular(List.of(pedido(9, null, "Clásico", "Clásico")), 15).get(0);
        assertEquals(1, t.getPedidos(), "Dos líneas del mismo shawarma cuentan como un pedido");
        assertEquals(9, t.getPromedioMinutos());
        assertEquals(0, t.getPreparacionMinutos());
    }
}
