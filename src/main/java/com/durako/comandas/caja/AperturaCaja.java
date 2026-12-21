package com.durako.comandas.caja;

import com.durako.comandas.usuario.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Con cuánto efectivo empezó la caja ese día (el sencillo para dar vuelto). */
@Entity
@Table(name = "apertura_caja")
@Getter @Setter
@NoArgsConstructor
public class AperturaCaja {

    @Id
    private LocalDate fecha;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal fondo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;
}
