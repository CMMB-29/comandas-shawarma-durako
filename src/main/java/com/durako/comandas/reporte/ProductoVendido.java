package com.durako.comandas.reporte;

import com.durako.comandas.carta.TipoProducto;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@AllArgsConstructor
public class ProductoVendido {

    private String nombre;
    private TipoProducto tipo;
    private long cantidad;
    private BigDecimal total;
}
