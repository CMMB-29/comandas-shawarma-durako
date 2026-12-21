package com.durako.comandas.pedido;

import java.time.LocalDate;

/** Lo que se recuerda de un cliente por su teléfono: nombre, dirección y cuántas veces pidió. */
public record ClienteFrecuente(String nombre, String telefono, String direccion, long pedidos, LocalDate ultimaVez) {
}
