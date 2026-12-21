package com.durako.comandas.carta;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProductoRepository extends JpaRepository<Producto, Integer> {

    List<Producto> findByTipoAndActivoTrueOrderByOrdenAscIdAsc(TipoProducto tipo);

    List<Producto> findByActivoTrueOrderByOrdenAscIdAsc();

    boolean existsByTipoAndActivoTrueAndNombreIgnoreCase(TipoProducto tipo, String nombre);

    boolean existsByTipoAndActivoTrueAndNombreIgnoreCaseAndIdNot(TipoProducto tipo, String nombre, Integer id);

    @Query("select coalesce(max(p.orden), 0) from Producto p where p.tipo = :tipo and p.activo = true")
    int maxOrden(@Param("tipo") TipoProducto tipo);
}
