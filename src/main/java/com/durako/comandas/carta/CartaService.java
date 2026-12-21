package com.durako.comandas.carta;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Todo lo que se puede cambiar de la carta: nombres, precios, lo que lleva, agotados y el orden. */
@Service
@RequiredArgsConstructor
@Transactional
public class CartaService {

    private static final BigDecimal PRECIO_MAXIMO = new BigDecimal("999.99");

    private final ProductoRepository repo;
    private final StockService existencias;

    // ---------- Consultas ----------

    @Transactional(readOnly = true)
    public List<Producto> listar(TipoProducto tipo) {
        return repo.findByTipoAndActivoTrueOrderByOrdenAscIdAsc(tipo);
    }

    @Transactional(readOnly = true)
    public List<Producto> productosActivos() {
        return repo.findByActivoTrueOrderByOrdenAscIdAsc();
    }

    /** La carta completa agrupada por tipo, en el orden de la carta. */
    @Transactional(readOnly = true)
    public Map<TipoProducto, List<Producto>> cartaCompleta() {
        Map<TipoProducto, List<Producto>> carta = new EnumMap<>(TipoProducto.class);
        for (TipoProducto t : TipoProducto.values()) {
            carta.put(t, repo.findByTipoAndActivoTrueOrderByOrdenAscIdAsc(t));
        }
        return carta;
    }

    @Transactional(readOnly = true)
    public Producto producto(Integer id) {
        return repo.findById(id)
                .filter(Producto::getActivo)
                .orElseThrow(() -> new IllegalArgumentException("Ese producto ya no está en la carta."));
    }

    // ---------- Cambios ----------

    public Producto crear(TipoProducto tipo, String nombre, String descripcion, BigDecimal precio, Integer unidades) {
        if (tipo == null) throw new IllegalArgumentException("Elige qué vas a agregar.");
        String n = validarNombre(nombre);
        if (repo.existsByTipoAndActivoTrueAndNombreIgnoreCase(tipo, n)) {
            throw new IllegalArgumentException("Ya hay " + articulo(tipo) + " \"" + n + "\" en " + tipo.getPlural().toLowerCase() + ".");
        }
        Producto p = new Producto();
        p.setTipo(tipo);
        p.setNombre(n);
        p.setDescripcion(validarDescripcion(descripcion));
        p.setPrecio(validarPrecio(precio));
        // Un shawarma, bebida o adicional sin precio no se puede vender todavía
        p.setDisponible(tipo == TipoProducto.SALSA || p.getPrecio().signum() > 0);
        p.setActivo(true);
        if (tipo == TipoProducto.BEBIDA && unidades == null) p.setStock(0);
        p.setOrden(repo.maxOrden(tipo) + 1);
        repo.save(p);
        if (unidades != null) {
            existencias.gestionar(p.getId(), "AJUSTAR", unidades, p.getStockMinimo(), 0L, "Alta del producto");
            p.setStock(unidades);
        }
        return p;
    }

    public Producto actualizar(Integer id, String nombre, String descripcion, BigDecimal precio) {
        Producto p = producto(id);
        String n = validarNombre(nombre);
        if (repo.existsByTipoAndActivoTrueAndNombreIgnoreCaseAndIdNot(p.getTipo(), n, p.getId())) {
            throw new IllegalArgumentException("Ya hay " + articulo(p.getTipo()) + " \"" + n + "\".");
        }
        p.setNombre(n);
        p.setDescripcion(validarDescripcion(descripcion));
        p.setPrecio(validarPrecio(precio));
        if (necesitaPrecio(p) && p.getPrecio().signum() == 0) {
            p.setDisponible(false);
        }
        return p;
    }

    /** Agotado ↔ disponible. */
    public Producto cambiarDisponible(Integer id) {
        Producto p = producto(id);
        if (p.isStockControlado() && p.getStock() == 0) throw new IllegalArgumentException("Repón existencias de " + p.getNombre() + " antes de activarlo.");
        if (!p.getDisponible() && necesitaPrecio(p) && p.getPrecio().signum() == 0) {
            throw new IllegalArgumentException("Ponle precio a \"" + p.getNombre() + "\" antes de activarlo.");
        }
        p.setDisponible(!p.getDisponible());
        return p;
    }

    /** Se quita de la carta. Las ventas pasadas lo siguen mostrando. */
    public Producto quitar(Integer id) {
        Producto p = producto(id);
        p.setActivo(false);
        p.setDisponible(false);
        return p;
    }

    /** Sube (-1) o baja (+1) un puesto en la carta. */
    public void mover(Integer id, int direccion) {
        Producto p = producto(id);
        List<Producto> lista = repo.findByTipoAndActivoTrueOrderByOrdenAscIdAsc(p.getTipo());
        int i = lista.indexOf(p);
        int j = i + (direccion < 0 ? -1 : 1);
        if (i < 0 || j < 0 || j >= lista.size()) return;
        // Se renumera todo para que no haya órdenes repetidos
        Producto otro = lista.get(j);
        lista.set(j, p);
        lista.set(i, otro);
        for (int k = 0; k < lista.size(); k++) {
            lista.get(k).setOrden(k + 1);
        }
    }

    /** Al empezar el día: todo lo que tiene precio vuelve a estar disponible. */
    public int todoDisponible() {
        int n = 0;
        for (Producto p : repo.findByActivoTrueOrderByOrdenAscIdAsc()) {
            if (!(p.isStockControlado() && p.getStock() == 0) && !p.getDisponible() && !(necesitaPrecio(p) && p.getPrecio().signum() == 0)) {
                p.setDisponible(true);
                n++;
            }
        }
        return n;
    }

    // ---------- Validaciones ----------

    private static boolean necesitaPrecio(Producto p) {
        return p.getTipo() != TipoProducto.SALSA;
    }

    private static String validarNombre(String nombre) {
        String n = nombre == null ? "" : nombre.trim().replaceAll("\\s+", " ");
        if (n.isEmpty()) throw new IllegalArgumentException("Escribe el nombre.");
        if (n.length() > 60) throw new IllegalArgumentException("El nombre puede tener hasta 60 letras.");
        return n;
    }

    private static String validarDescripcion(String descripcion) {
        List<String> partes = Producto.separar(descripcion);
        if (partes.isEmpty()) return null;
        String d = String.join(", ", partes);
        if (d.length() > 255) throw new IllegalArgumentException("Lo que lleva puede tener hasta 255 letras.");
        return d;
    }

    private static BigDecimal validarPrecio(BigDecimal precio) {
        if (precio == null) return BigDecimal.ZERO.setScale(2);
        if (precio.signum() < 0 || precio.compareTo(PRECIO_MAXIMO) > 0) {
            throw new IllegalArgumentException("El precio debe estar entre S/ 0 y S/ 999.99.");
        }
        return precio.setScale(2, RoundingMode.HALF_UP);
    }

    private static String articulo(TipoProducto t) {
        return switch (t) {
            case SHAWARMA -> "un shawarma";
            case BEBIDA -> "una bebida";
            case ADICIONAL -> "un adicional";
            case SALSA -> "una crema o salsa";
        };
    }
}
