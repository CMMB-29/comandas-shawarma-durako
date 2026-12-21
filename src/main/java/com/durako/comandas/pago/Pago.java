package com.durako.comandas.pago;

import com.durako.comandas.pedido.Pedido;
import com.durako.comandas.usuario.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "pago")
@Getter @Setter
@NoArgsConstructor
public class Pago {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pedido_id", nullable = false)
    private Pedido pedido;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal monto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MetodoPago metodo;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    /** Quién cobró (para la rendición de cada cajero o mozo). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    /** Número de operación de Yape o Plin, o el voucher de la tarjeta. */
    @Column(length = 40)
    private String referencia;

    /** Con cuánto pagó el cliente en efectivo (null = pago exacto o no aplica). */
    @Column(precision = 10, scale = 2)
    private BigDecimal recibido;

    /** Vuelto entregado en este pago. */
    public BigDecimal getVuelto() {
        if (recibido == null || monto == null) return BigDecimal.ZERO.setScale(2);
        return recibido.subtract(monto).max(BigDecimal.ZERO).setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
