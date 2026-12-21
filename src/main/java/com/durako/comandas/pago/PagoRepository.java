package com.durako.comandas.pago;

import com.durako.comandas.pedido.EstadoPedido;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface PagoRepository extends JpaRepository<Pago, Integer> {

    @Query("select pg from Pago pg left join fetch pg.usuario where pg.pedido.id = :pedidoId order by pg.id")
    List<Pago> findDelPedido(@Param("pedidoId") Integer pedidoId);

    @Query("select coalesce(sum(pg.monto - coalesce((select sum(d.monto) from Devolucion d where d.pago = pg and d.confirmadoEn is not null), 0)), 0) from Pago pg where pg.pedido.id = :pedidoId")
    BigDecimal sumarPagado(@Param("pedidoId") Integer pedidoId);

    /** [id del pedido, pagado] de varios pedidos a la vez. */
    @Query("select pg.pedido.id, sum(pg.monto - coalesce((select sum(d.monto) from Devolucion d where d.pago = pg and d.confirmadoEn is not null), 0)) from Pago pg where pg.pedido.id in :ids group by pg.pedido.id")
    List<Object[]> pagadoPorPedido(@Param("ids") Collection<Integer> ids);

    /** [fecha del pedido, método, monto] de los pagos de pedidos no anulados del rango. */
    @Query("""
            select p.fecha, pg.metodo, sum(pg.monto - coalesce((select sum(d.monto) from Devolucion d where d.pago = pg and d.confirmadoEn is not null), 0)) from Pago pg join pg.pedido p
            where p.fecha between :desde and :hasta and p.estado <> :anulado
            group by p.fecha, pg.metodo""")
    List<Object[]> porFechaYMetodo(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                                   @Param("anulado") EstadoPedido anulado);
}
