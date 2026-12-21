package com.durako.comandas.pedido;

import com.durako.comandas.carta.TipoProducto;
import com.durako.comandas.usuario.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Una comanda: lo que pidió un cliente, cómo se lo lleva y en qué va. */
@Entity
@Table(name = "pedido")
@Getter @Setter
@NoArgsConstructor
public class Pedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private LocalDate fecha;

    /** Número del día: #1, #2... (se reinicia cada día). */
    @Column(nullable = false)
    private Integer numero;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TipoPedido tipo;

    @Column(length = 80)
    private String cliente;

    @Column(length = 20)
    private String telefono;

    @Column(length = 200)
    private String direccion;

    @Column(length = 200)
    private String nota;

    @Column(name = "costo_delivery", nullable = false, precision = 8, scale = 2)
    private BigDecimal costoDelivery;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal total;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private EstadoPedido estado;

    @Column(nullable = false)
    private Boolean pagado;

    @Column(nullable = false)
    private long revision;
    @Column(name = "revision_cocina", nullable = false)
    private long revisionCocina;
    @Column(name = "cambio_cocina", length = 255)
    private String cambioCocina;
    @Column(name = "cambiado_en")
    private LocalDateTime cambiadoEn;

    public boolean isCambioPendiente() { return revision > revisionCocina; }


    @Column(name = "motivo_anulado", length = 200)
    private String motivoAnulado;

    @Column(name = "anulado_por", length = 40)
    private String anuladoPor;

    /** Administrador que autorizó (con su PIN) la anulación de un pedido ya cobrado. */
    @Column(name = "autorizado_por", length = 40)
    private String autorizadoPor;

    @Column(name = "anulado_en")
    private LocalDateTime anuladoEn;

    /** Descuento o cortesía sobre lo pedido (nunca mayor que el subtotal). */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal descuento = BigDecimal.ZERO.setScale(2);

    @Column(name = "descuento_motivo", length = 120)
    private String descuentoMotivo;

    @Column(name = "descuento_por", length = 40)
    private String descuentoPor;

    /** Delivery: quién lo lleva y desde cuándo está en camino. */
    @Column(length = 60)
    private String repartidor;

    @Column(name = "en_camino_en")
    private LocalDateTime enCaminoEn;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    @Column(name = "preparando_en")
    private LocalDateTime preparandoEn;

    @Column(name = "listo_en")
    private LocalDateTime listoEn;

    @Column(name = "entregado_en")
    private LocalDateTime entregadoEn;

    @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    @BatchSize(size = 50)
    private List<PedidoDetalle> detalles = new ArrayList<>();

    public void agregar(PedidoDetalle d) {
        d.setPedido(this);
        detalles.add(d);
    }

    /** "#12" */
    public String getEtiqueta() {
        return "#" + numero;
    }

    /** Segundos desde que se hizo el pedido (para el color de la comanda). */
    public long getSegundosEspera() {
        return creadoEn == null ? 0 : Math.max(0, Duration.between(creadoEn, LocalDateTime.now()).getSeconds());
    }

    public long getMinutosEspera() {
        return getSegundosEspera() / 60;
    }

    /** Minutos que tardó la cocina (de pedido a listo), o null si aún no está listo. */
    public Long getMinutosPreparacion() {
        return listoEn == null || creadoEn == null ? null : Duration.between(creadoEn, listoEn).toMinutes();
    }

    public List<PedidoDetalle> getShawarmas() {
        return detalles.stream().filter(d -> d.getTipo() == TipoProducto.SHAWARMA).toList();
    }

    public List<PedidoDetalle> getBebidas() {
        return detalles.stream().filter(d -> d.getTipo() != TipoProducto.SHAWARMA).toList();
    }

    public int getCantidadShawarmas() {
        return getShawarmas().stream().mapToInt(PedidoDetalle::getCantidad).sum();
    }

    public int getCantidadItems() {
        return detalles.stream().mapToInt(PedidoDetalle::getCantidad).sum();
    }

    /** "2 Clásico, 1 Maracuyá" */
    public String getResumen() {
        return String.join(", ", detalles.stream().map(d -> d.getCantidad() + " " + d.getNombre()).toList());
    }

    public boolean isDelivery() {
        return tipo == TipoPedido.DELIVERY;
    }

    public boolean isConDescuento() {
        return descuento != null && descuento.signum() > 0;
    }

    /** Es cortesía cuando el descuento cubre todo lo pedido. */
    public boolean isCortesia() {
        return isConDescuento() && subtotal != null && descuento.compareTo(subtotal) >= 0;
    }

    /** Delivery que ya salió con el repartidor y todavía no se cierra. */
    public boolean isEnCamino() {
        return enCaminoEn != null && estado != null && estado.isActivo();
    }

    /** Pedido de un día anterior que sigue abierto (por ejemplo, un "cobrar después" de anoche). */
    public boolean isDeDiaAnterior() {
        return fecha != null && fecha.isBefore(LocalDate.now());
    }
}
