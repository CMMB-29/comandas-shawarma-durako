package com.durako.comandas.pedido;

import com.durako.comandas.carta.Producto;
import com.durako.comandas.carta.TipoProducto;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Una línea del pedido: "2 × Clásico sin lechuga, con crema de ajo, + queso". */
@Entity
@Table(name = "pedido_detalle")
@Getter @Setter
@NoArgsConstructor
public class PedidoDetalle implements ItemConStock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pedido_id", nullable = false)
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    /** El nombre al momento de vender (si después se cambia en la carta, el historial no cambia). */
    @Column(nullable = false, length = 60)
    private String nombre;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TipoProducto tipo;

    @Column(nullable = false)
    private Integer cantidad;

    /** Precio del producto + adicionales, por unidad. */
    @Column(name = "precio_unitario", nullable = false, precision = 8, scale = 2)
    private BigDecimal precioUnitario;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal subtotal;

    /** Lo que se quita: "lechuga, papas al hilo". */
    @Column(length = 255)
    private String sin;

    @Column(length = 150)
    private String nota;

    /** Unidades de esta línea que realmente se descontaron del inventario. */
    @Column(name = "stock_descontado", nullable = false)
    private int stockDescontado;

    /** La cocina ya lo hizo (se marca tocando la línea en el KDS). */
    @Column(nullable = false)
    private Boolean hecho = false;

    @OneToMany(mappedBy = "detalle", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    @BatchSize(size = 100)
    private List<DetalleExtra> extras = new ArrayList<>();

    public void agregar(DetalleExtra e) {
        e.setDetalle(this);
        extras.add(e);
    }

    public List<String> getSalsas() {
        return extras.stream().filter(e -> e.getTipo() == TipoProducto.SALSA).map(DetalleExtra::getNombre).toList();
    }

    public List<DetalleExtra> getAdicionales() {
        return extras.stream().filter(e -> e.getTipo() == TipoProducto.ADICIONAL).toList();
    }

    public List<String> getSinLista() {
        return Producto.separar(sin);
    }

    public boolean isConNota() {
        return nota != null && !nota.isBlank();
    }
}
