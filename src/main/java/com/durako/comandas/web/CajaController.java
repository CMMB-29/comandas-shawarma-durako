package com.durako.comandas.web;

import com.durako.comandas.ajustes.AjustesService;
import com.durako.comandas.carta.CartaService;
import com.durako.comandas.carta.Producto;
import com.durako.comandas.carta.TipoProducto;
import com.durako.comandas.pago.CajaService;
import com.durako.comandas.pago.HistorialService;
import com.durako.comandas.pago.MetodoPago;
import com.durako.comandas.pago.OperacionService;
import com.durako.comandas.pago.Pago;
import com.durako.comandas.pedido.EstadoPedido;
import com.durako.comandas.pedido.LineaNueva;
import com.durako.comandas.pedido.Pedido;
import com.durako.comandas.pedido.PedidoService;
import com.durako.comandas.pedido.TipoPedido;
import com.durako.comandas.usuario.UsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** La caja: tomar pedidos, cobrar, entregar. */
@Controller
@RequestMapping("/caja")
@RequiredArgsConstructor
public class CajaController {

    private final CartaService cartaService;
    private final PedidoService pedidoService;
    private final CajaService cajaService;
    private final UsuarioService usuarioService;
    private final AjustesService ajustes;
    private final OperacionService operaciones;
    private final HistorialService historial;

    // =====================================================
    //  Pedido nuevo
    // =====================================================

    @GetMapping({"", "/"})
    public String nuevo(Model model) {
        llenarNuevo(model, cartaService, ajustes);
        return "caja/nuevo";
    }

    /** Lo que necesita la pantalla de pedido nuevo (la usan caja y mozo). */
    static void llenarNuevo(Model model, CartaService carta, AjustesService ajustes) {
        Map<TipoProducto, List<Producto>> c = carta.cartaCompleta();
        model.addAttribute("shawarmas", c.get(TipoProducto.SHAWARMA));
        model.addAttribute("bebidas", c.get(TipoProducto.BEBIDA));
        model.addAttribute("adicionales", c.get(TipoProducto.ADICIONAL));
        model.addAttribute("salsas", c.get(TipoProducto.SALSA));
        model.addAttribute("tipos", TipoPedido.values());
        model.addAttribute("metodos", MetodoPago.values());
        model.addAttribute("costoDelivery", ajustes.getCostoDelivery());
        model.addAttribute("montosDelivery", ajustes.getMontosDelivery());
    }

    @PostMapping("/pedido")
    public ResponseEntity<String> crear(HttpServletRequest req, Authentication auth) {
        try {
            return operaciones.ejecutar(req.getParameter("operacion"), Formulario.contenido(req), () -> {
                var usuario = usuarioService.porUsername(auth.getName());
                CajaService.Resultado r = cajaService.crearPedido(Formulario.datosPedido(req), usuario,
                        Formulario.metodo(req.getParameter("metodo")), Formulario.decimal(req.getParameter("recibido")),
                        req.getParameter("referencia"));
                Pedido p = r.pedido();
                return Json.ok("id", p.getId(), "numero", p.getNumero(), "total", p.getTotal(),
                        "vuelto", r.vuelto(), "pagado", r.pagado(), "delivery", p.isDelivery());
            });
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    /** Agotado ↔ disponible desde la misma caja (sin ir a Admin). */
    @PostMapping("/producto/{id}/disponible")
    public ResponseEntity<String> disponible(@PathVariable Integer id) {
        try {
            Producto p = cartaService.cambiarDisponible(id);
            return Json.ok("disponible", p.getDisponible(), "nombre", p.getNombre());
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    /** Cliente frecuente: con el teléfono se recupera su nombre y su última dirección. */
    @GetMapping("/cliente")
    public ResponseEntity<String> cliente(@RequestParam(required = false) String telefono) {
        return clienteJson(pedidoService, telefono);
    }

    static ResponseEntity<String> clienteJson(PedidoService pedidos, String telefono) {
        return pedidos.clientePorTelefono(telefono)
                .map(c -> Json.ok("encontrado", true, "nombre", c.nombre() == null ? "" : c.nombre(),
                        "direccion", c.direccion() == null ? "" : c.direccion(), "pedidos", c.pedidos(),
                        "ultimaVez", c.ultimaVez().toString()))
                .orElseGet(() -> Json.ok("encontrado", false));
    }

    // =====================================================
    //  Pedidos de hoy
    // =====================================================

    @GetMapping("/pedidos")
    public String pedidos(Model model) {
        llenarPedidos(model);
        return "caja/pedidos";
    }

    /** Solo la lista, para refrescar en tiempo real. */
    @GetMapping("/pedidos/lista")
    public String pedidosLista(Model model) {
        llenarPedidos(model);
        return "caja/pedidos :: lista";
    }

    private void llenarPedidos(Model model) {
        LocalDate hoy = LocalDate.now();
        List<Pedido> deHoy = pedidoService.delDia(hoy);
        List<Pedido> anteriores = pedidoService.pendientesAnteriores(hoy);
        List<Pedido> listos = new ArrayList<>();
        List<Pedido> enCocina = new ArrayList<>();
        List<Pedido> cerrados = new ArrayList<>();
        for (Pedido p : deHoy) {
            if (p.getEstado() == EstadoPedido.LISTO) listos.add(p);
            else if (p.getEstado().isEnCocina()) enCocina.add(p);
            else cerrados.add(p);
        }
        // Lo que está en cocina, del más antiguo al más nuevo (así se van a ir entregando)
        enCocina.sort((a, b) -> a.getNumero().compareTo(b.getNumero()));
        listos.sort((a, b) -> a.getNumero().compareTo(b.getNumero()));
        model.addAttribute("listos", listos);
        model.addAttribute("enCocina", enCocina);
        model.addAttribute("cerrados", cerrados);
        model.addAttribute("anteriores", anteriores);
        // Lo que falta cobrar de cada pedido
        List<Pedido> todos = new ArrayList<>(deHoy);
        todos.addAll(anteriores);
        List<Integer> ids = todos.stream().map(Pedido::getId).toList();
        Map<Integer, BigDecimal> pagado = cajaService.pagado(ids);
        Map<Integer, BigDecimal> saldos = new HashMap<>();
        for (Pedido p : todos) {
            saldos.put(p.getId(), p.getTotal().subtract(pagado.getOrDefault(p.getId(), BigDecimal.ZERO)).max(BigDecimal.ZERO));
        }
        model.addAttribute("saldos", saldos);
        model.addAttribute("devolucionesPendientes", historial.pendientesPorPedido(ids));
        model.addAttribute("vendidoHoy", deHoy.stream().filter(p -> p.getPagado() && p.getEstado() != EstadoPedido.ANULADO)
                .map(Pedido::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
        model.addAttribute("porCobrarAnteriores", anteriores.stream().map(p -> saldos.get(p.getId()))
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @GetMapping("/pedido/{id}")
    public String pedido(@PathVariable Integer id, Model model) {
        Pedido p = pedidoService.pedido(id);
        llenarDetalle(model, id, p, cajaService, historial);
        model.addAttribute("pinConfigurado", ajustes.getPinHash() != null);
        return "caja/pedido";
    }

    /** El detalle del pedido (lo usan caja y mozo). */
    static void llenarDetalle(Model model, Integer id, Pedido p, CajaService caja, HistorialService historial) {
        model.addAttribute("pedido", p);
        model.addAttribute("pagos", caja.pagos(id));
        model.addAttribute("movimientos", historial.movimientos(id));
        model.addAttribute("saldo", caja.saldo(p));
        model.addAttribute("pagadoNeto", historial.netoPagado(id));
        model.addAttribute("devoluciones", historial.devoluciones(id));
        model.addAttribute("metodos", MetodoPago.values());
    }

    @PostMapping("/pedido/{id}/cobrar")
    public ResponseEntity<String> cobrar(@PathVariable Integer id, HttpServletRequest req, Authentication auth) {
        try {
            return operaciones.ejecutar(req.getParameter("operacion"), Formulario.contenido(req), () -> {
                MetodoPago m = Formulario.metodo(req.getParameter("metodo"));
                if (m == null) throw new IllegalArgumentException("Elige cómo paga.");
                CajaService.Resultado r = cajaService.cobrar(id, m, Formulario.decimal(req.getParameter("monto")),
                        Formulario.decimal(req.getParameter("recibido")), req.getParameter("referencia"),
                        usuarioService.porUsername(auth.getName()));
                return Json.ok("numero", r.pedido().getNumero(), "vuelto", r.vuelto(), "pagado", r.pagado(),
                        "saldo", cajaService.saldo(r.pedido()));
            });
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    @PostMapping("/pedido/{id}/entregar")
    public ResponseEntity<String> entregar(@PathVariable Integer id) {
        try {
            Pedido p = pedidoService.entregar(id);
            return Json.ok("numero", p.getNumero());
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    /** El delivery sale con el repartidor (se puede cobrar al volver). */
    @PostMapping("/pedido/{id}/en-camino")
    public ResponseEntity<String> enCamino(@PathVariable Integer id, @RequestParam(required = false) String repartidor) {
        try {
            Pedido p = pedidoService.enCamino(id, repartidor);
            return Json.ok("numero", p.getNumero(), "repartidor", p.getRepartidor());
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    @PostMapping("/pedido/{id}/anular")
    public ResponseEntity<String> anular(@PathVariable Integer id, @RequestParam(required = false) String motivo,
                                         Authentication auth, HttpServletRequest req) {
        try {
            Pedido p = pedidoService.anular(id, motivo, Formulario.autorizacion(auth, req));
            return Json.ok("numero", p.getNumero(), "devolver", historial.pendiente(id));
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    @PostMapping("/pedido/{id}/descuento")
    public ResponseEntity<String> descuento(@PathVariable Integer id, Authentication auth, HttpServletRequest req) {
        try {
            Pedido p = pedidoService.fijarDescuento(id, Formulario.descuento(req), Formulario.autorizacion(auth, req));
            return Json.ok("total", p.getTotal(), "descuento", p.getDescuento(), "devolver", historial.pendiente(id));
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    // =====================================================
    //  Corregir un pedido
    // =====================================================

    @GetMapping("/pedido/{id}/editar")
    public String editor(@PathVariable Integer id, Model model) {
        Pedido p = pedidoService.pedido(id);
        model.addAttribute("pedido", p);
        var carta = cartaService.cartaCompleta();
        var productos = new ArrayList<Producto>();
        productos.addAll(carta.get(TipoProducto.SHAWARMA));
        productos.addAll(carta.get(TipoProducto.BEBIDA));
        model.addAttribute("productos", productos);
        model.addAttribute("adicionales", carta.get(TipoProducto.ADICIONAL));
        model.addAttribute("salsas", carta.get(TipoProducto.SALSA));
        var extrasCarta = new ArrayList<Producto>();
        extrasCarta.addAll(carta.get(TipoProducto.ADICIONAL));
        extrasCarta.addAll(carta.get(TipoProducto.SALSA));
        model.addAttribute("extrasCarta", extrasCarta);
        model.addAttribute("pagadoNeto", historial.netoPagado(id));
        return "caja/editar";
    }

    @PostMapping("/pedido/{id}/editar")
    public ResponseEntity<String> editar(@PathVariable Integer id, HttpServletRequest req, Authentication auth) {
        try {
            return operaciones.ejecutar(req.getParameter("operacion"), Formulario.contenido(req), () -> {
                String accion = req.getParameter("accion");
                LineaNueva linea = null;
                if (!"QUITAR".equals(accion)) {
                    List<LineaNueva> lista = Formulario.lineas(req);
                    if (lista.size() != 1 || Formulario.entero(req.getParameter("cantidad")) == null) {
                        throw new IllegalArgumentException("Revisa el producto y su cantidad.");
                    }
                    linea = lista.getFirst();
                }
                String revision = req.getParameter("revision");
                if (revision == null || !revision.matches("[0-9]{1,18}")) {
                    throw new IllegalArgumentException("Recarga la pantalla para obtener la revisión actual del pedido.");
                }
                Pedido p = pedidoService.editar(id, Long.valueOf(revision), accion,
                        Formulario.entero(req.getParameter("detalleId")), linea, req.getParameter("motivo"),
                        Formulario.autorizacion(auth, req));
                return Json.ok("total", p.getTotal(), "saldo", cajaService.saldo(p), "devolver", historial.pendiente(id),
                        "revision", p.getRevision());
            });
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    @PostMapping("/pedido/{id}/nota")
    public ResponseEntity<String> nota(@PathVariable Integer id, @RequestParam(required = false) String nota,
                                       @RequestParam(required = false) Long revision) {
        try {
            Pedido p = pedidoService.actualizarNota(id, nota, revision);
            return Json.ok("revision", p.getRevision());
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    @PostMapping("/pedido/{id}/devolucion")
    public ResponseEntity<String> devolucion(@PathVariable Integer id) {
        try {
            pedidoService.confirmarDevolucion(id);
            return Json.ok();
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    @GetMapping("/carta/stock")
    public ResponseEntity<String> stockCarta() {
        return Json.stockCarta(cartaService.productosActivos());
    }

    @GetMapping("/bebidas/stock")
    public ResponseEntity<String> stockBebidas() {
        return Json.stocks(cartaService.listar(TipoProducto.BEBIDA));
    }
}
