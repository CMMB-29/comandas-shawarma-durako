package com.durako.comandas.reporte;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * Lo que el dueño necesita para controlar el negocio, además de las ventas:
 * horas pico, quién vende, cuánto tarda la cocina y todo lo que mueve dinero hacia atrás
 * (anulaciones, descuentos y devoluciones).
 */
@Getter
@AllArgsConstructor
public class Indicadores {

    private List<VentaHora> porHora;
    private List<VentaUsuario> porUsuario;
    private Cocina cocina;
    /** Tiempo de cocina de cada shawarma, del más lento al más rápido. */
    private List<TiempoProducto> tiemposProducto;
    private List<Anulacion> anulaciones;
    private List<DescuentoAplicado> descuentos;
    private List<DevolucionHecha> devoluciones;

    /** El shawarma que más demora, o null si no hay pedidos terminados. */
    public TiempoProducto getMasLento() {
        return tiemposProducto.isEmpty() ? null : tiemposProducto.get(0);
    }

    public long getMaximoTiempoProducto() {
        return tiemposProducto.stream().mapToLong(TiempoProducto::getPromedioMinutos).max().orElse(0);
    }

    public BigDecimal getTotalAnulado() {
        return anulaciones.stream().map(Anulacion::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal getTotalDescuentos() {
        return descuentos.stream().map(DescuentoAplicado::getDescuento).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal getTotalDevuelto() {
        return devoluciones.stream().map(DevolucionHecha::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Anulaciones de pedidos que ya estaban cobrados (las que más hay que mirar). */
    public long getAnulacionesCobradas() {
        return anulaciones.stream().filter(a -> a.getCobrado().signum() > 0).count();
    }

    public boolean isSinNovedades() {
        return anulaciones.isEmpty() && descuentos.isEmpty() && devoluciones.isEmpty();
    }

    public VentaHora getHoraPico() {
        return porHora.stream().filter(h -> h.getPedidos() > 0).max(Comparator.comparing(VentaHora::getTotal)).orElse(null);
    }

    public BigDecimal getMaximoHora() {
        return porHora.stream().map(VentaHora::getTotal).max(Comparator.naturalOrder()).orElse(BigDecimal.ZERO);
    }

    public int porcentajeHora(VentaHora h) {
        BigDecimal max = getMaximoHora();
        return max.signum() == 0 ? 0 : h.getTotal().multiply(BigDecimal.valueOf(100)).divide(max, 0, RoundingMode.HALF_UP).intValue();
    }

    @Getter @AllArgsConstructor
    public static class VentaHora {
        private int hora;
        private long pedidos;
        private BigDecimal total;

        /** "13:00" */
        public String getEtiqueta() {
            return String.format("%02d:00", hora);
        }
    }

    @Getter @AllArgsConstructor
    public static class VentaUsuario {
        private String nombre;
        private long pedidos;
        private BigDecimal total;

        public BigDecimal getPromedio() {
            return pedidos == 0 ? BigDecimal.ZERO : total.divide(BigDecimal.valueOf(pedidos), 2, RoundingMode.HALF_UP);
        }
    }

    /** Tiempos de la cocina: del pedido a "listo". */
    @Getter @AllArgsConstructor
    public static class Cocina {
        private long medidos;
        private long promedioMinutos;
        private long maximoMinutos;
        /** Pedidos que pasaron el tiempo rojo de Ajustes. */
        private long demorados;
        private int minutosDemora;

        public int getPorcentajeATiempo() {
            return medidos == 0 ? 100 : (int) Math.round((medidos - demorados) * 100.0 / medidos);
        }
    }

    @Getter @AllArgsConstructor
    public static class Anulacion {
        private Integer pedidoId;
        private LocalDate fecha;
        private Integer numero;
        private BigDecimal total;
        /** Lo que se había cobrado al anular (se devolvió o falta devolver). */
        private BigDecimal cobrado;
        private String motivo;
        private String anuladoPor;
        private String autorizadoPor;
        private LocalDateTime anuladoEn;
    }

    @Getter @AllArgsConstructor
    public static class DescuentoAplicado {
        private Integer pedidoId;
        private LocalDate fecha;
        private Integer numero;
        private BigDecimal subtotal;
        private BigDecimal descuento;
        private String motivo;
        private String aplicadoPor;

        public boolean isCortesia() {
            return descuento.compareTo(subtotal) >= 0;
        }
    }

    @Getter @AllArgsConstructor
    public static class DevolucionHecha {
        private Integer pedidoId;
        private LocalDate fecha;
        private Integer numero;
        private BigDecimal monto;
        private String metodo;
        private String usuario;
        private LocalDateTime confirmadoEn;
    }
}
