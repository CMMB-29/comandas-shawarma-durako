package com.durako.comandas.ajustes;

/** La acción devuelve dinero de un pedido cobrado: la pantalla pide el PIN del administrador y reintenta. */
public class AutorizacionRequerida extends IllegalArgumentException {

    public AutorizacionRequerida(String mensaje) {
        super(mensaje);
    }
}
