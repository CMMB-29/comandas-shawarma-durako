package com.durako.comandas.reporte;

import com.durako.comandas.carta.TipoProducto;
import com.durako.comandas.pedido.Pedido;
import com.durako.comandas.pedido.PedidoDetalle;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Cuánto tarda la cocina con cada shawarma: promedio de los pedidos que lo llevaban,
 * desde que se tomó el pedido hasta que quedó listo, y cuánto de eso fue preparación.
 */
@Getter
@AllArgsConstructor
public class TiempoProducto {

    private String nombre;
    /** Pedidos terminados que lo llevaban. */
    private long pedidos;
    /** Del pedido a "listo" (lo que esperó el cliente). */
    private long promedioMinutos;
    /** De "preparando" a "listo". */
    private long preparacionMinutos;
    private long maximoMinutos;
    /** Pedidos que pasaron el tiempo rojo de Ajustes. */
    private long demorados;

    public int getPorcentajeATiempo() {
        return pedidos == 0 ? 100 : (int) Math.round((pedidos - demorados) * 100.0 / pedidos);
    }

    /** Ancho de la barra frente al producto más lento (0 a 100). */
    public int porcentaje(long maximo) {
        return maximo <= 0 ? 0 : (int) Math.min(100, Math.round(promedioMinutos * 100.0 / maximo));
    }

    /**
     * Agrupa por nombre de producto los pedidos que ya salieron de la cocina.
     * Un pedido con dos shawarmas distintos cuenta para los dos. Ordena del más lento al más rápido.
     */
    public static List<TiempoProducto> calcular(List<Pedido> pedidos, int minutosDemora) {
        Map<String, long[]> acumulado = new LinkedHashMap<>();   // [pedidos, segundos, pedidosConPrep, segundosPrep, maxSeg, demorados]
        for (Pedido p : pedidos) {
            if (p.getListoEn() == null || p.getCreadoEn() == null) continue;
            long espera = segundos(p.getCreadoEn(), p.getListoEn());
            long prep = p.getPreparandoEn() == null ? -1 : segundos(p.getPreparandoEn(), p.getListoEn());
            Set<String> nombres = new LinkedHashSet<>();
            for (PedidoDetalle d : p.getDetalles()) {
                if (d.getTipo() == TipoProducto.SHAWARMA) nombres.add(d.getNombre());
            }
            for (String n : nombres) {
                long[] a = acumulado.computeIfAbsent(n, k -> new long[6]);
                a[0]++;
                a[1] += espera;
                if (prep >= 0) { a[2]++; a[3] += prep; }
                a[4] = Math.max(a[4], espera);
                if (espera >= minutosDemora * 60L) a[5]++;
            }
        }
        List<TiempoProducto> lista = new ArrayList<>();
        acumulado.forEach((n, a) -> lista.add(new TiempoProducto(n, a[0], minutos(a[1], a[0]),
                minutos(a[3], a[2]), Math.round(a[4] / 60.0), a[5])));
        lista.sort(Comparator.comparingLong(TiempoProducto::getPromedioMinutos).reversed()
                .thenComparing(TiempoProducto::getNombre));
        return lista;
    }

    private static long segundos(LocalDateTime desde, LocalDateTime hasta) {
        return Math.max(0, Duration.between(desde, hasta).toSeconds());
    }

    private static long minutos(long segundos, long veces) {
        return veces == 0 ? 0 : Math.round(segundos / 60.0 / veces);
    }
}
