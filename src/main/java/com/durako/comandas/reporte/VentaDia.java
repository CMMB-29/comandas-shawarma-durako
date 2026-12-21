package com.durako.comandas.reporte;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Lo vendido en un día del rango. */
@Getter
@AllArgsConstructor
public class VentaDia {

    private LocalDate fecha;
    /** "Lunes", "Martes"... */
    private String diaSemana;
    private long pedidos;
    private BigDecimal total;
    private BigDecimal efectivo;
    /** Yape + Plin + tarjeta */
    private BigDecimal digital;
    private BigDecimal gastos;

    public BigDecimal getNeto() {
        return total.subtract(gastos);
    }
}
