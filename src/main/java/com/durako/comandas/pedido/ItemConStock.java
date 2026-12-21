package com.durako.comandas.pedido;

import com.durako.comandas.carta.Producto;

/** Producto o extra de un pedido con una reserva física de unidades. */
public interface ItemConStock {
    Producto getProducto();
    int getStockDescontado();
    void setStockDescontado(int unidades);
}
