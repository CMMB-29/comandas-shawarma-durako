package com.durako.comandas.reporte;

import com.durako.comandas.caja.Gasto;
import com.durako.comandas.carta.TipoProducto;
import com.durako.comandas.pedido.Pedido;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/** Reporte de ventas de un rango de fechas (un día, una semana, un mes...). */
@Getter
@AllArgsConstructor
public class ReporteRango {

    private java.time.LocalDate desde;
    private java.time.LocalDate hasta;
    private ResumenDia resumen;
    private List<VentaDia> porDia;
    private List<VentaPorTipo> porTipo;
    private List<ProductoVendido> masVendidos;
    /** Adicionales y salsas que más se piden. */
    private List<ProductoVendido> extras;
    private List<Gasto> gastos;
    private BigDecimal totalGastos;
    /** Cada pedido vendido (para el Excel). */
    private List<Pedido> pedidos;
    /** Horas pico, ventas por persona, cocina y control. */
    private Indicadores indicadores;

    public long getDias() {
        return ChronoUnit.DAYS.between(desde, hasta) + 1;
    }

    /** Lo vendido menos los gastos registrados en caja. */
    public BigDecimal getNeto() {
        return resumen.getTotal().subtract(totalGastos);
    }

    /** Promedio vendido por día con ventas. */
    public BigDecimal getPromedioDiario() {
        long conVentas = porDia.stream().filter(d -> d.getPedidos() > 0).count();
        return conVentas == 0 ? BigDecimal.ZERO
                : resumen.getTotal().divide(BigDecimal.valueOf(conVentas), 2, RoundingMode.HALF_UP);
    }

    /** El día que más se vendió, o null si no hubo ventas. */
    public VentaDia getMejorDia() {
        return porDia.stream().filter(d -> d.getPedidos() > 0)
                .max(Comparator.comparing(VentaDia::getTotal)).orElse(null);
    }

    /** El mayor total diario, para dibujar las barras. */
    public BigDecimal getMaximoDiario() {
        return porDia.stream().map(VentaDia::getTotal).max(Comparator.naturalOrder()).orElse(BigDecimal.ZERO);
    }

    /** Alto de la barra de un día, de 0 a 100 (el mejor día = 100). */
    public int porcentaje(VentaDia d) {
        BigDecimal maximo = getMaximoDiario();
        if (maximo.signum() == 0) return 0;
        return d.getTotal().multiply(BigDecimal.valueOf(100)).divide(maximo, 0, RoundingMode.HALF_UP).intValue();
    }

    public List<ProductoVendido> getShawarmas() {
        return masVendidos.stream().filter(p -> p.getTipo() == TipoProducto.SHAWARMA).toList();
    }

    public List<ProductoVendido> getBebidas() {
        return masVendidos.stream().filter(p -> p.getTipo() == TipoProducto.BEBIDA).toList();
    }

    public List<ProductoVendido> getAdicionales() {
        return extras.stream().filter(p -> p.getTipo() == TipoProducto.ADICIONAL).toList();
    }

    public List<ProductoVendido> getSalsas() {
        return extras.stream().filter(p -> p.getTipo() == TipoProducto.SALSA).toList();
    }

    /** El mayor de la lista de shawarmas, para dibujar las barras. */
    public long getMaximoShawarma() {
        return getShawarmas().stream().mapToLong(ProductoVendido::getCantidad).max().orElse(0);
    }
}
