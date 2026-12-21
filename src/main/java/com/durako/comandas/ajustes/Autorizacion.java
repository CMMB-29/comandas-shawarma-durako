package com.durako.comandas.ajustes;

/**
 * Quién pide una acción delicada (anular o devolver dinero de un pedido cobrado)
 * y el PIN de administrador que escribió, si lo escribió.
 */
public record Autorizacion(boolean admin, String pin) {

    public static Autorizacion deAdmin() {
        return new Autorizacion(true, null);
    }

    public static Autorizacion sinPin() {
        return new Autorizacion(false, null);
    }
}
