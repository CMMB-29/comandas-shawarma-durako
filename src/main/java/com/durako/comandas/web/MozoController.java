package com.durako.comandas.web;

import com.durako.comandas.ajustes.AjustesService;
import com.durako.comandas.carta.CartaService;
import com.durako.comandas.carta.TipoProducto;
import com.durako.comandas.pago.CajaService;
import com.durako.comandas.pago.HistorialService;
import com.durako.comandas.pago.OperacionService;
import com.durako.comandas.pedido.Pedido;
import com.durako.comandas.pedido.PedidoService;
import com.durako.comandas.usuario.UsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;

/** El mozo toma, cobra y entrega sus pedidos; la caja conserva la gestión general. */
@Controller
@RequestMapping("/mozo")
@RequiredArgsConstructor
public class MozoController {
    private final CartaService carta;
    private final PedidoService pedidos;
    private final CajaService caja;
    private final UsuarioService usuarios;
    private final AjustesService ajustes;
    private final OperacionService operaciones;
    private final HistorialService historial;

    @GetMapping({"", "/"})
    public String nuevo(Model model) {
        CajaController.llenarNuevo(model, carta, ajustes);
        return "caja/nuevo";
    }

    @PostMapping("/pedido")
    public ResponseEntity<String> crear(HttpServletRequest req, Authentication auth) {
        try {
            return operaciones.ejecutar(req.getParameter("operacion"), Formulario.contenido(req), () -> {
                var r = caja.crearPedido(Formulario.datosPedido(req), usuarios.porUsername(auth.getName()),
                        Formulario.metodo(req.getParameter("metodo")), Formulario.decimal(req.getParameter("recibido")),
                        req.getParameter("referencia"));
                return Json.ok("id", r.pedido().getId(), "numero", r.pedido().getNumero(), "total", r.pedido().getTotal(),
                        "vuelto", r.vuelto(), "pagado", r.pagado(), "delivery", r.pedido().isDelivery());
            });
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    @GetMapping("/pedidos")
    public String lista(Model model, Authentication auth) {
        llenarLista(model, auth.getName());
        return "mozo/pedidos";
    }

    @GetMapping("/pedidos/lista")
    public String fragmento(Model model, Authentication auth) {
        llenarLista(model, auth.getName());
        return "mozo/pedidos :: lista";
    }

    private void llenarLista(Model model, String username) {
        model.addAttribute("pedidos", pedidos.propiosDelDia(LocalDate.now(), username));
    }

    @GetMapping("/pedido/{id}")
    public String detalle(@PathVariable Integer id, Model model, Authentication auth) {
        Pedido p = propio(id, auth.getName());
        CajaController.llenarDetalle(model, id, p, caja, historial);
        return "caja/pedido";
    }

    private Pedido propio(Integer id, String username) {
        try {
            return pedidos.propio(id, username);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "El pedido no existe.");
        }
    }

    @PostMapping("/pedido/{id}/cobrar")
    public ResponseEntity<String> cobrar(@PathVariable Integer id, HttpServletRequest req, Authentication auth) {
        try {
            return operaciones.ejecutar(req.getParameter("operacion"), Formulario.contenido(req), () -> {
                var r = caja.cobrarPropio(id, auth.getName(), Formulario.metodo(req.getParameter("metodo")),
                        Formulario.decimal(req.getParameter("monto")), Formulario.decimal(req.getParameter("recibido")),
                        req.getParameter("referencia"), usuarios.porUsername(auth.getName()));
                return Json.ok("numero", r.pedido().getNumero(), "vuelto", r.vuelto(), "pagado", r.pagado(), "saldo", caja.saldo(r.pedido()));
            });
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    @PostMapping("/pedido/{id}/entregar")
    public ResponseEntity<String> entregar(@PathVariable Integer id, Authentication auth) {
        try {
            return Json.ok("numero", pedidos.entregarPropio(id, auth.getName()).getNumero());
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    @GetMapping("/cliente")
    public ResponseEntity<String> cliente(@RequestParam(required = false) String telefono) {
        return CajaController.clienteJson(pedidos, telefono);
    }

    @GetMapping("/carta/stock")
    public ResponseEntity<String> stockCarta() {
        return Json.stockCarta(carta.productosActivos());
    }

    @GetMapping("/bebidas/stock")
    public ResponseEntity<String> stock() {
        return Json.stocks(carta.listar(TipoProducto.BEBIDA));
    }
}
