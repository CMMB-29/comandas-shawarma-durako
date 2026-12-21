package com.durako.comandas.pedido;

import java.util.List;

/** Una línea tal como llega desde la caja (los precios NO vienen de la pantalla: se leen de la carta). */
public record LineaNueva(Integer productoId, int cantidad, List<Integer> adicionales, List<Integer> salsas,
                         List<String> sin, String nota) {
}
