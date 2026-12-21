package com.durako.comandas.pago;

import com.durako.comandas.pedido.Pedido;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;

/** Lectura de devoluciones para calcular el dinero neto aplicado a cada pedido. */
@Entity
@Table(name = "devolucion")
@Getter
public class Devolucion {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "pago_id")
    private Pago pago;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "pedido_id")
    private Pedido pedido;
    private BigDecimal monto;
    @Enumerated(EnumType.STRING)
    private MetodoPago metodo;
    @Column(name = "creado_en") private LocalDateTime creadoEn;
    @Column(name = "confirmado_en") private LocalDateTime confirmadoEn;
    private String usuario;
}
