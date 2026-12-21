package com.durako.comandas.caja;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Todo lo que se necesita para cerrar la caja de un día. */
@Getter
public class ResumenCierre {

    private final LocalDate fecha;
    private final boolean hoy;
    private final long pedidos;
    private final BigDecimal totalVendido;
    private final BigDecimal ventasEfectivo;
    private final BigDecimal ventasYape;
    private final BigDecimal ventasPlin;
    private final BigDecimal ventasTarjeta;
    private final List<Gasto> gastos;
    private final BigDecimal totalGastos;
    private final BigDecimal devolucionesPendientes;
    /** El cierre guardado de ese día, o null si todavía no se cerró. */
    private final CierreCaja cierre;

    /** La apertura del día (fondo inicial), o null si no se registró. */
    @Setter private AperturaCaja apertura;
    /** Cuánto cobró cada persona (para que cada uno rinda su efectivo). */
    @Setter private List<Rendicion> rendicion = List.of();
    /** Cobros de hoy que corresponden a pedidos de días anteriores. */
    @Setter private BigDecimal cobrosAnteriores = BigDecimal.ZERO;
    /** Descuentos y cortesías de los pedidos del día. */
    @Setter private BigDecimal descuentos = BigDecimal.ZERO;
    @Setter private long anulaciones;

    public ResumenCierre(LocalDate fecha, boolean hoy, long pedidos, BigDecimal totalVendido, BigDecimal ventasEfectivo,
                         BigDecimal ventasYape, BigDecimal ventasPlin, BigDecimal ventasTarjeta, List<Gasto> gastos,
                         BigDecimal totalGastos, BigDecimal devolucionesPendientes, CierreCaja cierre) {
        this.fecha = fecha;
        this.hoy = hoy;
        this.pedidos = pedidos;
        this.totalVendido = totalVendido;
        this.ventasEfectivo = ventasEfectivo;
        this.ventasYape = ventasYape;
        this.ventasPlin = ventasPlin;
        this.ventasTarjeta = ventasTarjeta;
        this.gastos = gastos;
        this.totalGastos = totalGastos;
        this.devolucionesPendientes = devolucionesPendientes;
        this.cierre = cierre;
    }

    public BigDecimal getVentasDigitales() {
        return ventasYape.add(ventasPlin).add(ventasTarjeta);
    }

    /** Efectivo del día sin contar el fondo inicial: cobros en efectivo − gastos. */
    public BigDecimal getEfectivoNeto() {
        return ventasEfectivo.subtract(totalGastos);
    }

    public BigDecimal getFondo() {
        return apertura == null ? BigDecimal.ZERO.setScale(2) : apertura.getFondo();
    }

    /** Lo que debería haber en el cajón: fondo + efectivo neto. */
    public BigDecimal getEfectivoEsperado() {
        return getFondo().add(getEfectivoNeto());
    }

    public BigDecimal getCobrosNetos() {
        return ventasEfectivo.add(getVentasDigitales());
    }
}
