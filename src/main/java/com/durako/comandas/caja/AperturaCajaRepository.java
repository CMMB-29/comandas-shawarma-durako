package com.durako.comandas.caja;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;

public interface AperturaCajaRepository extends JpaRepository<AperturaCaja, LocalDate> {

    @Query("select a from AperturaCaja a join fetch a.usuario where a.fecha = :fecha")
    Optional<AperturaCaja> findDelDia(@Param("fecha") LocalDate fecha);
}
