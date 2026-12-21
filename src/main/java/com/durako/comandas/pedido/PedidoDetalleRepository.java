package com.durako.comandas.pedido;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface PedidoDetalleRepository extends JpaRepository<PedidoDetalle, Integer> {

    /** [nombre, tipo, cantidad, total] de lo vendido en el rango, de más a menos. */
    @Query("""
            select d.nombre, d.tipo, sum(d.cantidad), sum(d.subtotal) from PedidoDetalle d join d.pedido p
            where p.fecha between :desde and :hasta and p.pagado = true and p.estado <> :anulado
            group by d.nombre, d.tipo
            order by sum(d.cantidad) desc, d.nombre""")
    List<Object[]> masVendidos(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                               @Param("anulado") EstadoPedido anulado);

    /** [nombre, tipo, cantidad, total cobrado] de adicionales y salsas elegidos en el rango. */
    @Query("""
            select e.nombre, e.tipo, sum(d.cantidad), sum(e.precio * d.cantidad) from DetalleExtra e
            join e.detalle d join d.pedido p
            where p.fecha between :desde and :hasta and p.pagado = true and p.estado <> :anulado
            group by e.nombre, e.tipo
            order by sum(d.cantidad) desc, e.nombre""")
    List<Object[]> extrasVendidos(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                                  @Param("anulado") EstadoPedido anulado);
}
