package com.durako.comandas.caja;

import com.durako.comandas.usuario.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Resumen guardado de los movimientos de caja de un día. */
@Entity
@Table(name = "cierre_caja")
@Getter @Setter
@NoArgsConstructor
public class CierreCaja {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, unique = true)
    private LocalDate fecha;

    @Column(name = "fondo_inicial", nullable = false, precision = 10, scale = 2)
    private BigDecimal fondoInicial;

    @Column(name = "ventas_efectivo", nullable = false, precision = 10, scale = 2)
    private BigDecimal ventasEfectivo;

    @Column(name = "ventas_digitales", nullable = false, precision = 10, scale = 2)
    private BigDecimal ventasDigitales;

    @Column(name = "pedidos_cobrados")
    private Long pedidosCobrados;
    @Column(name = "total_vendido", precision = 10, scale = 2)
    private BigDecimal totalVendido;
    @Column(name = "ventas_yape", precision = 10, scale = 2)
    private BigDecimal ventasYape;
    @Column(name = "ventas_plin", precision = 10, scale = 2)
    private BigDecimal ventasPlin;
    @Column(name = "ventas_tarjeta", precision = 10, scale = 2)
    private BigDecimal ventasTarjeta;
    @Column(name = "devoluciones_pendientes", precision = 10, scale = 2)
    private BigDecimal devolucionesPendientes;
    /** Parte de los cobros del día que corresponde a pedidos de días anteriores. */
    @Column(name = "cobros_anteriores", precision = 10, scale = 2)
    private BigDecimal cobrosAnteriores;
    @Column(precision = 10, scale = 2)
    private BigDecimal descuentos;
    private Long anulaciones;

    public BigDecimal getCobrosNetos() { return ventasEfectivo.add(ventasDigitales); }
    public boolean isDesgloseDigital() { return ventasYape != null && ventasPlin != null && ventasTarjeta != null; }
    public BigDecimal getEfectivoNeto() { return ventasEfectivo.subtract(gastos); }
    public boolean isConFondo() { return fondoInicial != null && fondoInicial.signum() > 0; }
    public boolean isConteoRegistrado() { return contado != null && diferencia != null; }

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal gastos;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal esperado;

    /** Conteo físico registrado en cierres anteriores; null cuando no se realizó. */
    @Column(precision = 10, scale = 2)
    private BigDecimal contado;

    /** contado - esperado en cierres con conteo: positivo sobra, negativo falta. */
    @Column(precision = 10, scale = 2)
    private BigDecimal diferencia;

    @Column(length = 255)
    private String observacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "cerrado_en", nullable = false)
    private LocalDateTime cerradoEn;
}
