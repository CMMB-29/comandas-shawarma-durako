package com.durako.comandas.caja;

import java.math.BigDecimal;

/**
 * Lo que cobró una persona en el día, neto de las devoluciones que confirmó.
 * efectivoAEntregar = efectivo − gastos que pagó de la caja.
 */
public record Rendicion(String username, String nombre, long cobros, BigDecimal efectivo, BigDecimal yape,
                        BigDecimal plin, BigDecimal tarjeta, BigDecimal gastos) {

    public BigDecimal getDigital() {
        return yape.add(plin).add(tarjeta);
    }

    public BigDecimal getTotal() {
        return efectivo.add(getDigital());
    }

    public BigDecimal getEfectivoAEntregar() {
        return efectivo.subtract(gastos);
    }

    // Accesos con prefijo "get" para Thymeleaf/SpEL
    public String getNombre() { return nombre; }
    public String getUsername() { return username; }
    public long getCobros() { return cobros; }
    public BigDecimal getEfectivo() { return efectivo; }
    public BigDecimal getYape() { return yape; }
    public BigDecimal getPlin() { return plin; }
    public BigDecimal getTarjeta() { return tarjeta; }
    public BigDecimal getGastos() { return gastos; }
}
