package com.durako.comandas.pedido;

import com.durako.comandas.ajustes.Autorizacion;
import com.durako.comandas.ajustes.AutorizacionService;
import com.durako.comandas.carta.Producto;
import com.durako.comandas.carta.ProductoRepository;
import com.durako.comandas.carta.TipoProducto;
import com.durako.comandas.pago.HistorialService;
import com.durako.comandas.usuario.Rol;
import com.durako.comandas.usuario.Usuario;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Crear pedidos y moverlos por la cocina: en cola → preparando → listo → entregado. */
@Service
@RequiredArgsConstructor
@Transactional
public class PedidoService {

    static final int MAXIMO_LINEAS = 40;
    static final int MAXIMO_CANTIDAD = 50;
    static final int MAXIMO_EXTRAS = 12;
    private static final BigDecimal DELIVERY_MAXIMO = new BigDecimal("99");
    /** Cuánto tiempo se siguen viendo en la cocina los pedidos que ya salieron (para poder regresarlos). */
    private static final int MINUTOS_LISTOS_VISIBLES = 30;

    private final PedidoRepository pedidoRepository;
    private final PedidoDetalleRepository detalleRepository;
    private final ProductoRepository productoRepository;
    private final ApplicationEventPublisher eventos;
    private final com.durako.comandas.pago.HistorialService historial;
    private final com.durako.comandas.carta.StockService stock;
    private final NumeracionPedidoService numeracion;
    private final AutorizacionService autorizacion;

    // =====================================================
    //  Pedido nuevo
    // =====================================================

    /**
     * Arma el pedido con los precios de la carta (nunca con los que manda la pantalla),
     * le da su número del día y lo manda a la cocina. Si solo hay bebidas, queda listo al toque.
     */
    public Pedido crear(DatosPedido datos, Usuario usuario) {
        if (datos == null || datos.lineas() == null || datos.lineas().isEmpty()) {
            throw new IllegalArgumentException("El pedido está vacío.");
        }
        if (datos.lineas().size() > MAXIMO_LINEAS) {
            throw new IllegalArgumentException("Máximo " + MAXIMO_LINEAS + " líneas por pedido.");
        }
        TipoPedido tipo = datos.tipo() == null ? TipoPedido.LLEVAR : datos.tipo();

        Pedido p = new Pedido();
        p.setTipo(tipo);
        p.setCliente(limpio(datos.cliente(), 80));
        p.setTelefono(telefono(datos.telefono()));
        p.setDireccion(tipo == TipoPedido.DELIVERY ? limpio(datos.direccion(), 200) : null);
        p.setNota(limpio(datos.nota(), 200));
        if (tipo == TipoPedido.DELIVERY && p.getDireccion() == null) {
            throw new IllegalArgumentException("Escribe la dirección del delivery.");
        }
        p.setCostoDelivery(tipo == TipoPedido.DELIVERY ? costoDelivery(datos.costoDelivery()) : BigDecimal.ZERO.setScale(2));

        Map<Integer, Producto> productos = cargarProductos(datos.lineas());
        BigDecimal subtotal = BigDecimal.ZERO;
        boolean vaACocina = false;
        for (LineaNueva linea : datos.lineas()) {
            PedidoDetalle d = armarLinea(linea, productos);
            p.agregar(d);
            subtotal = subtotal.add(d.getSubtotal());
            vaACocina |= d.getTipo().isVaACocina();
        }
        p.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        Descuento desc = datos.descuento();
        if (desc != null && !desc.isVacio()) {
            if (usuario != null && usuario.getRol() == Rol.MOZO) {
                throw new IllegalArgumentException("Los descuentos los aplica caja o administración.");
            }
            p.setDescuento(montoDescuento(p.getSubtotal(), desc));
            p.setDescuentoMotivo(motivoDescuento(desc));
            p.setDescuentoPor(usuario == null ? null : usuario.getUsername());
        }
        p.setTotal(Calculo.total(subtotal, p.getCostoDelivery(), tipo, p.getDescuento()));

        LocalDateTime ahora = LocalDateTime.now();
        p.setFecha(ahora.toLocalDate());
        p.setCreadoEn(ahora);
        p.setEstado(vaACocina ? EstadoPedido.PENDIENTE : EstadoPedido.LISTO);
        if (!vaACocina) p.setListoEn(ahora);
        // Una cortesía completa (total cero) no tiene nada que cobrar
        p.setPagado(p.getTotal().signum() == 0);
        p.setUsuario(usuario);
        p.setNumero(numeracion.siguiente(p.getFecha()));
        pedidoRepository.save(p);
        stock.sincronizar(p, List.of(), "Pedido " + p.getEtiqueta());
        historial.registrar(p.getId(), "CREADO", "Pedido registrado en caja.");
        if (p.isConDescuento()) {
            historial.registrar(p.getId(), p.isCortesia() ? "CORTESÍA" : "DESCUENTO",
                    "S/ " + p.getDescuento().toPlainString() + " · " + p.getDescuentoMotivo());
        }

        avisar(p, vaACocina ? CambioPedidoEvent.Tipo.NUEVO : CambioPedidoEvent.Tipo.LISTO);
        return p;
    }

    private Map<Integer, Producto> cargarProductos(List<LineaNueva> lineas) {
        Set<Integer> ids = new HashSet<>();
        for (LineaNueva l : lineas) {
            if (l == null) continue;
            if (l.productoId() != null) ids.add(l.productoId());
            if (l.adicionales() != null) ids.addAll(l.adicionales());
            if (l.salsas() != null) ids.addAll(l.salsas());
        }
        ids.remove(null);
        Map<Integer, Producto> m = new HashMap<>();
        productoRepository.findAllById(ids).forEach(prod -> m.put(prod.getId(), prod));
        return m;
    }

    private PedidoDetalle armarLinea(LineaNueva linea, Map<Integer, Producto> productos) {
        if (linea == null || linea.productoId() == null) {
            throw new IllegalArgumentException("Hay una línea sin producto.");
        }
        Producto prod = productos.get(linea.productoId());
        if (prod == null || !prod.getActivo() || !prod.getTipo().isVendible()) {
            throw new IllegalArgumentException("Un producto del pedido ya no está en la carta. Actualiza la pantalla.");
        }
        if (!prod.getDisponible()) {
            throw new IllegalArgumentException(prod.getNombre() + " está agotado.");
        }
        if (linea.cantidad() < 1 || linea.cantidad() > MAXIMO_CANTIDAD) {
            throw new IllegalArgumentException("La cantidad de " + prod.getNombre() + " debe ser entre 1 y " + MAXIMO_CANTIDAD + ".");
        }

        PedidoDetalle d = new PedidoDetalle();
        d.setProducto(prod);
        d.setNombre(prod.getNombre());
        d.setTipo(prod.getTipo());
        d.setCantidad(linea.cantidad());
        d.setNota(limpio(linea.nota(), 150));
        d.setHecho(false);

        List<BigDecimal> preciosExtras = new ArrayList<>();
        if (prod.getTipo() == TipoProducto.SHAWARMA) {
            for (Producto extra : extras(linea.adicionales(), TipoProducto.ADICIONAL, productos)) {
                d.agregar(extra(extra));
                preciosExtras.add(extra.getPrecio());
            }
            for (Producto salsa : extras(linea.salsas(), TipoProducto.SALSA, productos)) {
                d.agregar(extra(salsa));
                preciosExtras.add(salsa.getPrecio());
            }
            d.setSin(sin(linea.sin(), prod));
        }

        d.setPrecioUnitario(Calculo.precioUnitario(prod.getPrecio(), preciosExtras));
        if (d.getPrecioUnitario().signum() <= 0) {
            throw new IllegalArgumentException(prod.getNombre() + " no tiene precio. Pónselo en Admin > Carta.");
        }
        d.setSubtotal(Calculo.subtotal(d.getPrecioUnitario(), d.getCantidad()));
        return d;
    }

    /** Adicionales o salsas válidos, sin repetir, en el orden en que se eligieron. */
    private List<Producto> extras(List<Integer> ids, TipoProducto tipo, Map<Integer, Producto> productos) {
        List<Producto> lista = new ArrayList<>();
        if (ids == null) return lista;
        for (Integer id : new LinkedHashSet<>(ids)) {
            Producto e = id == null ? null : productos.get(id);
            if (e == null || e.getTipo() != tipo || !e.getActivo()) {
                throw new IllegalArgumentException("Un adicional o salsa ya no está en la carta. Actualiza la pantalla.");
            }
            if (!e.getDisponible()) {
                throw new IllegalArgumentException(e.getNombre() + " está agotado.");
            }
            lista.add(e);
        }
        if (lista.size() > MAXIMO_EXTRAS) {
            throw new IllegalArgumentException("Máximo " + MAXIMO_EXTRAS + " " + tipo.getPlural().toLowerCase() + " por shawarma.");
        }
        return lista;
    }

    private static DetalleExtra extra(Producto p) {
        DetalleExtra e = new DetalleExtra();
        e.setProducto(p);
        e.setTipo(p.getTipo());
        e.setNombre(p.getNombre());
        e.setPrecio(p.getPrecio());
        return e;
    }

    /** Solo se aceptan cosas que de verdad lleva ese shawarma. */
    private static String sin(List<String> quitar, Producto prod) {
        if (quitar == null || quitar.isEmpty()) return null;
        List<String> lleva = prod.getIngredientes();
        List<String> sin = new ArrayList<>();
        for (String q : quitar) {
            if (q == null) continue;
            String b = q.trim();
            lleva.stream().filter(i -> i.equalsIgnoreCase(b)).findFirst()
                    .filter(i -> !sin.contains(i))
                    .ifPresent(sin::add);
        }
        return sin.isEmpty() ? null : String.join(", ", sin).toLowerCase(Locale.forLanguageTag("es-PE"));
    }

    // =====================================================
    //  Cocina
    // =====================================================

    /** Lo que la cocina tiene que hacer, del más antiguo al más nuevo. */
    @Transactional(readOnly = true)
    public List<Pedido> enCocina() {
        return cargar(pedidoRepository.findPorEstados(List.of(EstadoPedido.PENDIENTE, EstadoPedido.PREPARANDO)));
    }

    /** Los que salieron hace poco (por si hay que regresar alguno a la cocina). */
    @Transactional(readOnly = true)
    public List<Pedido> listosRecientes() {
        return cargar(pedidoRepository.findListosDesde(EstadoPedido.LISTO,
                LocalDateTime.now().minusMinutes(MINUTOS_LISTOS_VISIBLES)));
    }

    public Pedido empezar(Integer id) {
        Pedido p = buscar(id);
        if (p.getEstado() == EstadoPedido.PENDIENTE) {
            p.setEstado(EstadoPedido.PREPARANDO);
            p.setPreparandoEn(LocalDateTime.now());
            historial.registrar(id, "PREPARANDO", "Cocina comenzó la preparación.");
            avisar(p, CambioPedidoEvent.Tipo.CAMBIO);
        }
        return p;
    }

    public Pedido listo(Integer id, Long revision) {
        Pedido p = buscar(id);
        if (!p.getEstado().isEnCocina()) {
            throw new IllegalArgumentException("El pedido " + p.getEtiqueta() + " ya no está en la cocina.");
        }
        comprobarRevision(p, revision);
        p.setRevisionCocina(p.getRevision());
        LocalDateTime ahora = LocalDateTime.now();
        if (p.getPreparandoEn() == null) p.setPreparandoEn(ahora);
        p.setEstado(EstadoPedido.LISTO);
        p.setListoEn(ahora);
        p.getDetalles().forEach(d -> d.setHecho(true));
        historial.registrar(id, "LISTO", "Pedido terminado en cocina.");
        avisar(p, CambioPedidoEvent.Tipo.LISTO);
        return p;
    }

    /** Se marcó listo por error: vuelve a la cocina. */
    public Pedido regresarACocina(Integer id) {
        Pedido p = buscar(id);
        if (p.getEstado() != EstadoPedido.LISTO) {
            throw new IllegalArgumentException("Solo se puede regresar un pedido que está listo y sin entregar.");
        }
        p.setEstado(EstadoPedido.PREPARANDO);
        p.setListoEn(null);
        historial.registrar(id, "REGRESÓ A COCINA", "Pedido devuelto a preparación.");
        avisar(p, CambioPedidoEvent.Tipo.CAMBIO);
        return p;
    }

    /** La cocina toca una línea para marcarla hecha (o desmarcarla). */
    public PedidoDetalle marcarHecho(Integer detalleId, Long revision, Boolean hecho) {
        PedidoDetalle d = detalleRepository.findById(detalleId)
                .orElseThrow(() -> new IllegalArgumentException("Esa línea ya no existe."));
        Pedido p = buscar(d.getPedido().getId());
        if (!p.getEstado().isEnCocina()) {
            throw new IllegalArgumentException("El pedido " + p.getEtiqueta() + " ya no está en la cocina.");
        }
        comprobarRevision(p, revision);
        if (hecho == null) throw new IllegalArgumentException("Indica si la línea está hecha.");
        d.setHecho(hecho);
        historial.registrar(p.getId(), "LÍNEA DE COCINA", (d.getHecho() ? "Hecho: " : "Pendiente: ") + d.getNombre());
        if (p.getEstado() == EstadoPedido.PENDIENTE) {
            p.setEstado(EstadoPedido.PREPARANDO);
            p.setPreparandoEn(LocalDateTime.now());
        }
        avisar(p, CambioPedidoEvent.Tipo.CAMBIO);
        return d;
    }

    // =====================================================
    //  Caja
    // =====================================================

    @Transactional(readOnly = true)
    public List<Pedido> delDia(LocalDate fecha) {
        return cargar(pedidoRepository.findDelDia(fecha));
    }

    @Transactional(readOnly = true)
    public Pedido pedido(Integer id) {
        Pedido p = pedidoRepository.findConUsuario(id)
                .orElseThrow(() -> new IllegalArgumentException("El pedido no existe."));
        cargar(List.of(p));
        p.getDetalles().forEach(d -> d.getProducto().getIngredientes());
        return p;
    }

    @Transactional(readOnly = true)
    public List<Pedido> propiosDelDia(LocalDate fecha, String username) {
        return cargar(pedidoRepository.findPropiosDelDia(fecha, username));
    }

    @Transactional(readOnly = true)
    public Pedido propio(Integer id, String username) {
        Pedido p = pedidoRepository.findPropio(id, username)
            .orElseThrow(() -> new IllegalArgumentException("El pedido no existe."));
        cargar(List.of(p));
        return p;
    }

    public Pedido entregarPropio(Integer id, String username) {
        Pedido p = buscar(id);
        comprobarPropietario(p, username);
        return entregar(id);
    }

    public void comprobarPropietario(Pedido p, String username) {
        if (p.getUsuario() == null || !p.getUsuario().getUsername().equals(username)) {
            throw new IllegalArgumentException("El pedido no existe o no te pertenece.");
        }
    }

    /** Se entrega al cliente. Tiene que estar pagado. */
    public Pedido entregar(Integer id) {
        Pedido p = buscar(id);
        if (!p.getEstado().isActivo()) {
            throw new IllegalArgumentException("El pedido " + p.getEtiqueta() + " ya está cerrado.");
        }
        if (!p.getPagado()) {
            throw new IllegalArgumentException("Primero cobra el pedido " + p.getEtiqueta() + ".");
        }
        LocalDateTime ahora = LocalDateTime.now();
        if (p.getListoEn() == null) p.setListoEn(ahora);
        p.setEstado(EstadoPedido.ENTREGADO);
        p.setEntregadoEn(ahora);
        historial.registrar(id, "ENTREGADO", "Pedido entregado al cliente.");
        avisar(p, CambioPedidoEvent.Tipo.CAMBIO);
        return p;
    }

    /**
     * Anula un pedido. Uno ya entregado solo lo puede anular el administrador.
     * Si ya se cobró algo, la caja necesita el PIN del administrador (hay que devolver dinero).
     */
    public Pedido anular(Integer id, String motivo, Autorizacion a) {
        Pedido p = buscar(id);
        boolean esAdmin = a != null && a.admin();
        if (p.getEstado() == EstadoPedido.ANULADO) {
            throw new IllegalArgumentException("El pedido " + p.getEtiqueta() + " ya estaba anulado.");
        }
        if (p.getEstado() == EstadoPedido.ENTREGADO && !esAdmin) {
            throw new IllegalArgumentException("Un pedido entregado solo lo puede anular el administrador.");
        }
        String m = limpio(motivo, 200);
        if (m == null || m.length() < 3) {
            throw new IllegalArgumentException("Escribe por qué se anula (por ejemplo: \"el cliente se fue\").");
        }
        BigDecimal cobrado = historial.netoPagado(id);
        String autorizo = null;
        if (cobrado.signum() > 0 && !esAdmin) {
            autorizo = autorizacion.autorizar(a, "El pedido " + p.getEtiqueta() + " ya está cobrado (S/ "
                    + cobrado.setScale(2, RoundingMode.HALF_UP).toPlainString() + "): anularlo obliga a devolver el dinero.");
        }
        if (p.getEstado() != EstadoPedido.ENTREGADO) stock.liberar(p, "Anulación " + p.getEtiqueta() + ": " + m);
        p.setEstado(EstadoPedido.ANULADO);
        p.setMotivoAnulado(m);
        p.setAnuladoPor(HistorialService.usuario());
        p.setAutorizadoPor(autorizo);
        p.setAnuladoEn(LocalDateTime.now());
        historial.prepararDevoluciones(id);
        historial.registrar(id, "ANULADO", m + (autorizo == null ? "" : " · Autorizado con " + autorizo));
        avisar(p, CambioPedidoEvent.Tipo.CAMBIO);
        return p;
    }

    /** Aplica, cambia o quita (valor cero) el descuento de un pedido abierto. */
    public Pedido fijarDescuento(Integer id, Descuento d, Autorizacion a) {
        Pedido p = buscar(id);
        if (!p.getEstado().isActivo()) {
            throw new IllegalArgumentException("Los pedidos entregados o anulados no se pueden modificar.");
        }
        if (d == null || d.isVacio()) {
            p.setDescuento(BigDecimal.ZERO.setScale(2));
            p.setDescuentoMotivo(null);
            p.setDescuentoPor(null);
        } else {
            p.setDescuento(montoDescuento(p.getSubtotal(), d));
            p.setDescuentoMotivo(motivoDescuento(d));
            p.setDescuentoPor(HistorialService.usuario());
        }
        BigDecimal totalAnterior = p.getTotal();
        recalcular(p, a, "Ese descuento");
        historial.registrar(id, p.isCortesia() ? "CORTESÍA" : "DESCUENTO", p.isConDescuento()
                ? "S/ " + p.getDescuento().toPlainString() + " · " + p.getDescuentoMotivo()
                : "Se quitó el descuento.");
        historial.registrar(id, "TOTAL CORREGIDO", "S/ " + totalAnterior.toPlainString() + " → S/ " + p.getTotal().toPlainString());
        avisar(p, CambioPedidoEvent.Tipo.CAMBIO);
        return p;
    }

    /** El delivery sale con el repartidor. */
    public Pedido enCamino(Integer id, String repartidor) {
        Pedido p = buscar(id);
        if (p.getTipo() != TipoPedido.DELIVERY) {
            throw new IllegalArgumentException("Solo los pedidos de delivery salen con repartidor.");
        }
        if (!p.getEstado().isActivo()) {
            throw new IllegalArgumentException("El pedido " + p.getEtiqueta() + " ya está cerrado.");
        }
        String quien = limpio(repartidor, 60);
        if (quien == null || quien.length() < 2) {
            throw new IllegalArgumentException("Escribe quién lleva el pedido.");
        }
        p.setRepartidor(quien);
        p.setEnCaminoEn(LocalDateTime.now());
        if (p.getListoEn() == null) p.setListoEn(p.getEnCaminoEn());
        if (p.getEstado().isEnCocina()) {
            p.setEstado(EstadoPedido.LISTO);
            p.setRevisionCocina(p.getRevision());
        }
        historial.registrar(id, "EN CAMINO", "Salió con " + quien);
        avisar(p, CambioPedidoEvent.Tipo.CAMBIO);
        return p;
    }

    /** Pedidos de días anteriores que siguen abiertos (sin cobrar o sin entregar). */
    @Transactional(readOnly = true)
    public List<Pedido> pendientesAnteriores(LocalDate hoy) {
        return cargar(pedidoRepository.findAbiertosAntesDe(hoy, List.of(EstadoPedido.ENTREGADO, EstadoPedido.ANULADO)));
    }

    /** El último pedido con ese teléfono (para autocompletar el cliente del delivery). */
    @Transactional(readOnly = true)
    public Optional<ClienteFrecuente> clientePorTelefono(String telefono) {
        String t;
        try {
            t = telefono(telefono);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        if (t == null) return Optional.empty();
        List<Pedido> previos = pedidoRepository.findPorTelefono(t, org.springframework.data.domain.PageRequest.of(0, 1));
        if (previos.isEmpty()) return Optional.empty();
        Pedido u = previos.getFirst();
        return Optional.of(new ClienteFrecuente(u.getCliente(), u.getTelefono(), u.getDireccion(),
                pedidoRepository.countByTelefonoAndEstadoNot(t, EstadoPedido.ANULADO), u.getFecha()));
    }

    /** Lo usa la caja al registrar un pago. */
    public void marcarPagado(Pedido p, boolean pagado) {
        p.setPagado(pagado);
        avisar(p, CambioPedidoEvent.Tipo.CAMBIO);
    }

    /** Modifica una línea con el pedido bloqueado y comprueba que la pantalla siga vigente. */
    public Pedido editar(Integer id, Long revision, String accion, Integer detalleId, LineaNueva nueva, String motivo,
                         Autorizacion autorizar) {
        Pedido p = buscar(id);
        comprobarRevision(p, revision);
        if (!p.getEstado().isActivo()) throw new IllegalArgumentException("Los pedidos entregados o anulados no se pueden editar.");
        String razon = limpio(motivo, 200);
        if (razon == null || razon.length() < 3) throw new IllegalArgumentException("Escribe el motivo del cambio (al menos 3 caracteres).");
        var reservas = stock.capturar(p);
        String cambio;
        if ("AGREGAR".equals(accion)) {
            if (p.getDetalles().size() >= MAXIMO_LINEAS) throw new IllegalArgumentException("El pedido ya tiene el máximo de líneas.");
            if (nueva == null) throw new IllegalArgumentException("Elige el producto que vas a agregar.");
            PedidoDetalle d = armarLinea(nueva, cargarProductos(List.of(nueva)));
            p.agregar(d);
            cambio = "Agregar: " + resumenLinea(d);
        } else {
            PedidoDetalle d = p.getDetalles().stream().filter(l -> l.getId().equals(detalleId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Esa línea no pertenece al pedido. Recarga la pantalla."));
            String antes = resumenLinea(d);
            if ("QUITAR".equals(accion)) {
                if (p.getDetalles().size() == 1) throw new IllegalArgumentException("No puedes dejar el pedido vacío. Usa Anular pedido para retirarlo completo.");
                p.getDetalles().remove(d);
                cambio = "Retirar: " + antes;
            } else if ("CAMBIAR".equals(accion)) {
                corregirLinea(d, nueva);
                String despues = resumenLinea(d);
                if (antes.equals(despues)) throw new IllegalArgumentException("No hay cambios que guardar.");
                historial.registrar(id, "LÍNEA ANTERIOR", antes);
                historial.registrar(id, "LÍNEA CORREGIDA", despues);
                cambio = "Corregir " + d.getNombre() + ": " + d.getCantidad() + " unidad(es). " + razon;
            } else throw new IllegalArgumentException("Elige agregar, corregir o retirar una línea.");
        }
        stock.sincronizar(p, reservas, "Corrección " + p.getEtiqueta() + ": " + razon);
        BigDecimal anterior = p.getTotal();
        recalcular(p, autorizar, "Esa corrección");
        boolean faltaCocina = p.getDetalles().stream().anyMatch(d -> d.getTipo().isVaACocina() && !d.getHecho());
        if (faltaCocina) {
            if (p.getEstado() == EstadoPedido.LISTO) p.setEstado(EstadoPedido.PREPARANDO);
            p.setListoEn(null);
        } else {
            p.setEstado(EstadoPedido.LISTO);
            if (p.getListoEn() == null) p.setListoEn(LocalDateTime.now());
        }
        p.setRevision(p.getRevision() + 1);
        p.setCambiadoEn(LocalDateTime.now());
        p.setCambioCocina(limpio(cambio + " · Motivo: " + razon, 255));
        historial.registrar(id, "EDICIÓN", cambio + " · " + razon);
        historial.registrar(id, "TOTAL CORREGIDO", "S/ " + anterior.toPlainString() + " → S/ " + p.getTotal().toPlainString());
        avisar(p, CambioPedidoEvent.Tipo.EDICION);
        return p;
    }

    private void corregirLinea(PedidoDetalle d, LineaNueva nueva) {
        if (nueva == null || !d.getProducto().getId().equals(nueva.productoId())) {
            throw new IllegalArgumentException("Para cambiar de producto, agrega el nuevo y retira la línea anterior.");
        }
        if (nueva.cantidad() < 1 || nueva.cantidad() > MAXIMO_CANTIDAD) throw new IllegalArgumentException("La cantidad debe ser entre 1 y 50.");
        Producto prod = d.getProducto();
        if (nueva.cantidad() > d.getCantidad() && (!prod.getActivo() || !prod.getDisponible())) {
            throw new IllegalArgumentException("No puedes aumentar la cantidad de un producto agotado o retirado de la carta.");
        }
        List<DetalleExtra> elegidos = new ArrayList<>();
        if (d.getTipo() == TipoProducto.SHAWARMA) {
            Map<Integer, Producto> productos = cargarProductos(List.of(nueva));
            elegidos.addAll(extrasCorregidos(d, nueva.adicionales(), TipoProducto.ADICIONAL, productos));
            elegidos.addAll(extrasCorregidos(d, nueva.salsas(), TipoProducto.SALSA, productos));
        }
        BigDecimal base = d.getPrecioUnitario().subtract(d.getExtras().stream().map(DetalleExtra::getPrecio).reduce(BigDecimal.ZERO, BigDecimal::add));
        String sin = d.getTipo() == TipoProducto.SHAWARMA ? sin(nueva.sin(), prod) : null;
        String nota = limpio(nueva.nota(), 150);
        boolean recetaCambio = !java.util.Objects.equals(d.getSin(), sin) || !java.util.Objects.equals(d.getNota(), nota)
            || !firmaExtras(d.getExtras()).equals(firmaExtras(elegidos));
        if (nueva.cantidad() > d.getCantidad() || recetaCambio) d.setHecho(false);
        d.setCantidad(nueva.cantidad()); d.setSin(sin); d.setNota(nota);
        d.getExtras().clear(); elegidos.forEach(d::agregar);
        d.setPrecioUnitario(Calculo.precioUnitario(base, elegidos.stream().map(DetalleExtra::getPrecio).toList()));
        d.setSubtotal(Calculo.subtotal(d.getPrecioUnitario(), d.getCantidad()));
    }

    private List<DetalleExtra> extrasCorregidos(PedidoDetalle d, List<Integer> ids, TipoProducto tipo, Map<Integer, Producto> productos) {
        List<DetalleExtra> resultado = new ArrayList<>();
        if (ids == null) return resultado;
        if (ids.size() > MAXIMO_EXTRAS) throw new IllegalArgumentException("Máximo 12 adicionales o salsas por línea.");
        for (Integer id : new LinkedHashSet<>(ids)) {
            if (id == null) throw new IllegalArgumentException("Revisa los adicionales seleccionados.");
            DetalleExtra original = d.getExtras().stream().filter(e -> e.getTipo() == tipo && e.getProducto().getId().equals(id)).findFirst().orElse(null);
            if (original != null) {
                resultado.add(original);
            } else resultado.add(extra(extras(List.of(id), tipo, productos).getFirst()));
        }
        return resultado;
    }

    private static Set<Integer> firmaExtras(List<DetalleExtra> extras) {
        Set<Integer> ids = new HashSet<>(); extras.forEach(e -> ids.add(e.getProducto().getId())); return ids;
    }

    private static String resumenLinea(PedidoDetalle d) {
        return d.getCantidad() + " × " + d.getNombre() + " · S/ " + d.getSubtotal().toPlainString()
            + (d.getSin() == null ? "" : " · Sin " + d.getSin())
            + (d.getExtras().isEmpty() ? "" : " · " + String.join(", ", d.getExtras().stream().map(DetalleExtra::getNombre).toList()))
            + (d.getNota() == null ? "" : " · Nota: " + d.getNota());
    }

    private static void comprobarRevision(Pedido p, Long revision) {
        if (revision == null || revision != p.getRevision()) throw new IllegalArgumentException("El pedido cambió en otra pantalla. Recarga antes de continuar.");
    }

    public void confirmarCambio(Integer id, Long revision) {
        Pedido p = buscar(id); comprobarRevision(p, revision);
        p.setRevisionCocina(p.getRevision());
        historial.registrar(id, "CAMBIO LEÍDO", "Cocina confirmó la revisión " + p.getRevision());
        avisar(p, CambioPedidoEvent.Tipo.CAMBIO);
    }

    public Pedido actualizarNota(Integer id, String nota, Long revision) {
        Pedido p = buscar(id);
        if (!p.getEstado().isEnCocina()) throw new IllegalArgumentException("Solo puedes corregir notas de pedidos que siguen en cocina.");
        comprobarRevision(p, revision);
        p.setNota(limpio(nota, 200));
        p.setRevision(p.getRevision() + 1);
        p.setCambiadoEn(LocalDateTime.now());
        p.setCambioCocina(limpio("Nota general corregida: " + (p.getNota() == null ? "sin nota" : p.getNota()), 255));
        historial.registrar(id, "NOTA", p.getNota() == null ? "Se quitó la nota." : p.getNota());
        avisar(p, CambioPedidoEvent.Tipo.EDICION);
        return p;
    }

    public void confirmarDevolucion(Integer id) {
        Pedido p = buscar(id);
        historial.confirmarDevoluciones(id);
        if (p.getEstado() != EstadoPedido.ANULADO) {
            p.setPagado(historial.netoPagado(id).compareTo(p.getTotal()) >= 0);
            avisar(p, CambioPedidoEvent.Tipo.CAMBIO);
        }
    }

    /**
     * Vuelve a sumar el pedido (líneas − descuento + delivery). Si con eso hay que devolver
     * más dinero ya cobrado, la caja necesita el PIN del administrador.
     */
    private void recalcular(Pedido p, Autorizacion a, String accion) {
        Integer id = p.getId();
        BigDecimal pendienteAntes = historial.pendiente(id);
        BigDecimal subtotal = p.getDetalles().stream().map(PedidoDetalle::getSubtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        p.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        p.setDescuento(Calculo.descuentoAplicable(p.getSubtotal(), p.getDescuento()));
        if (p.getDescuento().signum() == 0) {
            p.setDescuentoMotivo(null);
            p.setDescuentoPor(null);
        }
        p.setTotal(Calculo.total(p.getSubtotal(), p.getCostoDelivery(), p.getTipo(), p.getDescuento()));
        historial.ajustarDevoluciones(id, p.getTotal());
        BigDecimal pendienteDespues = historial.pendiente(id);
        if (pendienteDespues.compareTo(pendienteAntes) > 0 && (a == null || !a.admin())) {
            String quien = autorizacion.autorizar(a, accion + " obliga a devolver S/ "
                    + pendienteDespues.subtract(pendienteAntes).setScale(2, RoundingMode.HALF_UP).toPlainString() + " ya cobrados.");
            historial.registrar(id, "AUTORIZACIÓN", "Devolución autorizada con " + quien);
        }
        p.setPagado(historial.netoPagado(id).compareTo(p.getTotal()) >= 0 && pendienteDespues.signum() == 0);
    }

    private static BigDecimal montoDescuento(BigDecimal subtotal, Descuento d) {
        if (d.tipo() == null) throw new IllegalArgumentException("Elige si el descuento es en soles o en porcentaje.");
        if (d.valor().signum() < 0) throw new IllegalArgumentException("El descuento no puede ser negativo.");
        BigDecimal monto;
        if (d.tipo() == Descuento.Tipo.PORCENTAJE) {
            if (d.valor().compareTo(BigDecimal.valueOf(100)) > 0) {
                throw new IllegalArgumentException("El descuento puede ser de hasta 100 %.");
            }
            monto = Calculo.porcentaje(subtotal, d.valor());
        } else {
            monto = d.valor().setScale(2, RoundingMode.HALF_UP);
        }
        if (monto.compareTo(subtotal) > 0) {
            throw new IllegalArgumentException("El descuento (S/ " + monto.toPlainString() + ") no puede ser mayor que lo pedido (S/ "
                    + subtotal.toPlainString() + ").");
        }
        return monto;
    }

    private static String motivoDescuento(Descuento d) {
        String m = limpio(d.motivo(), 120);
        if (m == null || m.length() < 3) {
            throw new IllegalArgumentException("Escribe el motivo del descuento (por ejemplo: \"cliente frecuente\").");
        }
        return m;
    }

    public Pedido buscar(Integer id) {
        return pedidoRepository.buscarBloqueando(id)
                .orElseThrow(() -> new IllegalArgumentException("El pedido no existe."));
    }

    // =====================================================
    //  Auxiliares
    // =====================================================

    /** Deja cargadas las líneas y sus extras (las pantallas se dibujan fuera de la transacción). */
    private static List<Pedido> cargar(List<Pedido> pedidos) {
        for (Pedido p : pedidos) {
            for (PedidoDetalle d : p.getDetalles()) {
                d.getExtras().size();
            }
        }
        return pedidos;
    }

    private void avisar(Pedido p, CambioPedidoEvent.Tipo tipo) {
        eventos.publishEvent(new CambioPedidoEvent(p.getId(), p.getNumero(), tipo, p.getUsuario() == null ? null : p.getUsuario().getUsername()));
    }

    private static BigDecimal costoDelivery(BigDecimal costo) {
        if (costo == null) return BigDecimal.ZERO.setScale(2);
        if (costo.signum() < 0 || costo.compareTo(DELIVERY_MAXIMO) > 0) {
            throw new IllegalArgumentException("El delivery debe estar entre S/ 0 y S/ 99.");
        }
        return costo.setScale(2, RoundingMode.HALF_UP);
    }

    /** "987 654 321" -> "987654321" (así se encuentra al cliente aunque lo escriban distinto). */
    static String telefono(String t) {
        String limpio = limpio(t, 20);
        if (limpio == null) return null;
        String digitos = limpio.replaceAll("[\\s().-]", "");
        if (!digitos.matches("\\+?\\d{6,15}")) {
            throw new IllegalArgumentException("Revisa el teléfono: solo números.");
        }
        return digitos;
    }

    static String limpio(String s, int max) {
        if (s == null) return null;
        String t = s.trim().replaceAll("\\s+", " ");
        if (t.isEmpty()) return null;
        return t.length() > max ? t.substring(0, max) : t;
    }
}
