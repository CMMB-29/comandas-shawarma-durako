package com.durako.comandas.pedido;

import com.durako.comandas.carta.Producto;
import com.durako.comandas.carta.TipoProducto;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Una crema/salsa o un adicional elegido para una línea (por cada unidad). */
@Entity
@Table(name = "detalle_extra")
@Getter @Setter
@NoArgsConstructor
public class DetalleExtra implements ItemConStock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "detalle_id", nullable = false)
    private PedidoDetalle detalle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TipoProducto tipo;

    @Column(nullable = false, length = 60)
    private String nombre;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal precio;

    @Column(name = "stock_descontado", nullable = false)
    private int stockDescontado;
}
