package com.durako.comandas.reporte;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Lo vendido en un día: pedidos pagados y cuánto entró por cada método. */
@Getter
@AllArgsConstructor
public class ResumenDia {

    private long pedidos;
    private BigDecimal total;
    private BigDecimal efectivo;
    private BigDecimal yape;
    private BigDecimal plin;
    private BigDecimal tarjeta;

    public BigDecimal getDigital() {
        return yape.add(plin).add(tarjeta);
    }

    public BigDecimal getTicketPromedio() {
        return pedidos == 0 ? BigDecimal.ZERO : total.divide(BigDecimal.valueOf(pedidos), 2, RoundingMode.HALF_UP);
    }
}
