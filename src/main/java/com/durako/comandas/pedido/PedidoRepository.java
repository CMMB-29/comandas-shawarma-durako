package com.durako.comandas.pedido;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PedidoRepository extends JpaRepository<Pedido, Integer> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Pedido p where p.id = :id")
    Optional<Pedido> buscarBloqueando(@Param("id") Integer id);



    @Query("select p from Pedido p join fetch p.usuario where p.estado in :estados order by p.creadoEn, p.id")
    List<Pedido> findPorEstados(@Param("estados") Collection<EstadoPedido> estados);

    @Query("select p from Pedido p where p.estado = :estado and p.listoEn >= :desde order by p.listoEn desc")
    List<Pedido> findListosDesde(@Param("estado") EstadoPedido estado, @Param("desde") LocalDateTime desde);

    @Query("select p from Pedido p join fetch p.usuario where p.fecha = :fecha order by p.numero desc")
    List<Pedido> findDelDia(@Param("fecha") LocalDate fecha);

    @Query("select p from Pedido p join fetch p.usuario where p.id = :id")
    Optional<Pedido> findConUsuario(@Param("id") Integer id);

    /** Los del día del mozo y los suyos de días anteriores que siguen abiertos. */
    @Query("""
            select p from Pedido p join fetch p.usuario u
            where u.username = :username and (p.fecha = :fecha
                  or (p.fecha < :fecha and p.estado <> com.durako.comandas.pedido.EstadoPedido.ENTREGADO
                      and p.estado <> com.durako.comandas.pedido.EstadoPedido.ANULADO))
            order by p.fecha desc, p.numero desc""")
    List<Pedido> findPropiosDelDia(@Param("fecha") LocalDate fecha, @Param("username") String username);

    @Query("select p from Pedido p join fetch p.usuario where p.fecha < :hoy and p.estado not in :cerrados order by p.fecha, p.numero")
    List<Pedido> findAbiertosAntesDe(@Param("hoy") LocalDate hoy, @Param("cerrados") Collection<EstadoPedido> cerrados);

    @Query("select p from Pedido p where p.telefono = :telefono and p.estado <> com.durako.comandas.pedido.EstadoPedido.ANULADO order by p.id desc")
    List<Pedido> findPorTelefono(@Param("telefono") String telefono, org.springframework.data.domain.Pageable pagina);

    long countByTelefonoAndEstadoNot(String telefono, EstadoPedido estado);

    @Query("select p from Pedido p join fetch p.usuario u where p.id = :id and u.username = :username")
    Optional<Pedido> findPropio(@Param("id") Integer id, @Param("username") String username);

    /** Pedidos vendidos (pagados y no anulados) de un rango, para los reportes. */
    @Query("""
            select p from Pedido p
            where p.fecha between :desde and :hasta and p.pagado = true and p.estado <> :anulado
            order by p.fecha, p.numero""")
    List<Pedido> findVendidos(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                              @Param("anulado") EstadoPedido anulado);

    /** [cantidad de pedidos, total vendido] */
    @Query("""
            select count(p), coalesce(sum(p.total), 0) from Pedido p
            where p.fecha between :desde and :hasta and p.pagado = true and p.estado <> :anulado""")
    List<Object[]> resumen(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                           @Param("anulado") EstadoPedido anulado);
}
