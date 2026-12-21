package com.durako.comandas.pedido;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reserva el número del día sin bloquear rangos de la tabla de pedidos. */
@Service
@RequiredArgsConstructor
@Transactional
public class NumeracionPedidoService {
    private final JdbcTemplate jdbc;

    public int siguiente(LocalDate fecha) {
        jdbc.update("insert into contador_pedido (fecha, numero) values (?, 1) on duplicate key update numero = numero + 1", fecha);
        return jdbc.queryForObject("select numero from contador_pedido where fecha = ? for update", Integer.class, fecha);
    }
}
