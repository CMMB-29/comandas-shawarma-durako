package com.durako.comandas.carta;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Un shawarma, una bebida, un adicional o una crema/salsa. */
@Entity
@Table(name = "producto")
@Getter @Setter
@NoArgsConstructor
public class Producto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TipoProducto tipo;

    @Column(nullable = false, length = 60)
    private String nombre;

    /** Lo que lleva, separado por comas: "Tortilla árabe, lechuga, papas al hilo". */
    @Column(length = 255)
    private String descripcion;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal precio;

    /** FALSE = agotado por hoy (no se puede pedir). */
    @Column(nullable = false)
    private Boolean disponible;

    /** FALSE = se quitó de la carta (se guarda para el historial de ventas). */
    @Column(nullable = false)
    private Boolean activo;

    @Column(nullable = false)
    private Integer orden;

    /** Solo se escribe desde StockService para no sobrescribir ventas concurrentes. */
    @Column(updatable = false)
    private Integer stock;
    @Column(name = "stock_minimo", nullable = false, updatable = false)
    private int stockMinimo = 5;
    @Column(name = "stock_revision", nullable = false, updatable = false)
    private long stockRevision;

    public Boolean getDisponible() {
        return Boolean.TRUE.equals(disponible) && (!isStockControlado() || stock > 0);
    }
    public boolean isStockControlado() { return stock != null; }
    public boolean isStockBajo() { return isStockControlado() && stock <= stockMinimo; }

    /** Cada cosa que lleva, por separado: ["Tortilla árabe", "lechuga", ...]. */
    public List<String> getIngredientes() {
        return separar(descripcion);
    }

    /** "Tortilla árabe, lechuga, papas al hilo y porción de pollo." */
    public String getDescripcionLegible() {
        List<String> partes = getIngredientes();
        if (partes.isEmpty()) return "";
        if (partes.size() == 1) return partes.get(0) + ".";
        return String.join(", ", partes.subList(0, partes.size() - 1)) + " y " + partes.get(partes.size() - 1) + ".";
    }

    public boolean isGratis() {
        return precio == null || precio.signum() == 0;
    }

    /** Separa "a, b y c" en ["a", "b", "c"]. Acepta comas, punto y coma, " y " o saltos de línea. */
    public static List<String> separar(String texto) {
        List<String> partes = new ArrayList<>();
        if (texto == null) return partes;
        for (String p : texto.replace('\n', ',').replace(';', ',').split(",|\\s+y\\s+")) {
            String limpio = p.trim();
            if (limpio.endsWith(".")) limpio = limpio.substring(0, limpio.length() - 1).trim();
            if (!limpio.isEmpty() && partes.stream().noneMatch(limpio::equalsIgnoreCase)) {
                partes.add(limpio);
            }
        }
        return partes;
    }
}
