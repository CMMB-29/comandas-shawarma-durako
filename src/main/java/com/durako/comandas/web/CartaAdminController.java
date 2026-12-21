package com.durako.comandas.web;

import com.durako.comandas.carta.CartaService;
import com.durako.comandas.carta.Producto;
import com.durako.comandas.carta.TipoProducto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Admin > Carta: agregar, editar, agotar, ordenar y quitar shawarmas, bebidas, adicionales y salsas. */
@Controller
@RequestMapping("/admin/carta")
@RequiredArgsConstructor
public class CartaAdminController {

    private final CartaService cartaService;
    private final com.durako.comandas.carta.StockService stock;
    private final com.durako.comandas.pago.OperacionService operaciones;

    @GetMapping
    public String carta(@RequestParam(required = false) String tab, Model model) {
        Map<TipoProducto, List<Producto>> carta = cartaService.cartaCompleta();
        TipoProducto actual = tipo(tab, TipoProducto.SHAWARMA);
        Map<String, Integer> cuentas = new LinkedHashMap<>();
        carta.forEach((tipo, productos) -> cuentas.put(tipo.name(), productos.size()));
        model.addAttribute("carta", carta);
        model.addAttribute("lista", carta.get(actual));
        model.addAttribute("cuentas", cuentas);
        model.addAttribute("tipos", TipoProducto.values());
        model.addAttribute("tab", actual);
        model.addAttribute("movimientosStock", stock.movimientos(actual));
        return "admin/carta";
    }

    @PostMapping
    public String crear(@RequestParam String tipo,
                        @RequestParam(required = false) String nombre,
                        @RequestParam(required = false) String descripcion,
                        @RequestParam(required = false) String precio,
                        @RequestParam(required = false) Integer unidades,
                        RedirectAttributes flash) {
        TipoProducto t = tipo(tipo, null);
        try {
            Producto p = cartaService.crear(t, nombre, descripcion, Formulario.decimal(precio), unidades);
            flash.addFlashAttribute("ok", "\"" + p.getNombre() + "\" agregado a " + t.getPlural().toLowerCase()
                    + (p.getDisponible() ? "." : (p.isStockControlado() && p.getStock() == 0 ? ". Registra sus existencias y verifica el precio para venderlo." : ". Ponle precio para poder venderlo.")));
            flash.addFlashAttribute("resaltar", p.getId());
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            flash.addFlashAttribute("nuevasUnidades", unidades);
            flash.addFlashAttribute("nuevoNombre", nombre);
            flash.addFlashAttribute("nuevaDescripcion", descripcion);
            flash.addFlashAttribute("nuevoPrecio", precio);
        }
        return volver(t);
    }

    @PostMapping("/{id}")
    public String actualizar(@PathVariable Integer id,
                             @RequestParam(required = false) String nombre,
                             @RequestParam(required = false) String descripcion,
                             @RequestParam(required = false) String precio,
                             RedirectAttributes flash) {
        try {
            Producto p = cartaService.actualizar(id, nombre, descripcion, Formulario.decimal(precio));
            flash.addFlashAttribute("ok", "\"" + p.getNombre() + "\" guardado.");
            flash.addFlashAttribute("resaltar", p.getId());
            return volver(p.getTipo());
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return volverA(id);
        }
    }

    @PostMapping("/{id}/disponible")
    public String disponible(@PathVariable Integer id, RedirectAttributes flash) {
        try {
            Producto p = cartaService.cambiarDisponible(id);
            flash.addFlashAttribute("ok", "\"" + p.getNombre() + "\" " + (p.getDisponible() ? "disponible." : "agotado por hoy."));
            return volver(p.getTipo());
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return volverA(id);
        }
    }

    @PostMapping("/{id}/quitar")
    public String quitar(@PathVariable Integer id, RedirectAttributes flash) {
        try {
            Producto p = cartaService.quitar(id);
            flash.addFlashAttribute("ok", "\"" + p.getNombre() + "\" se quitó de la carta.");
            return volver(p.getTipo());
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/carta";
        }
    }

    @PostMapping("/{id}/stock")
    public org.springframework.http.ResponseEntity<String> stock(@PathVariable Integer id,
            @RequestParam String accion, @RequestParam Integer cantidad, @RequestParam Integer minimo,
            @RequestParam(required = false) Long revision, @RequestParam String motivo,
            jakarta.servlet.http.HttpServletRequest req) {
        try {
            return operaciones.ejecutar(req.getParameter("operacion"), Formulario.contenido(req), () -> {
                stock.gestionar(id, accion, cantidad, minimo, revision, motivo);
                return Json.ok();
            });
        } catch (IllegalArgumentException e) { return Json.error(e); }
    }

    @PostMapping("/{id}/mover")
    public String mover(@PathVariable Integer id, @RequestParam int direccion, RedirectAttributes flash) {
        try {
            cartaService.mover(id, direccion);
            flash.addFlashAttribute("resaltar", id);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return volverA(id);
    }

    @PostMapping("/todo-disponible")
    public String todoDisponible(@RequestParam(required = false) String tab, RedirectAttributes flash) {
        int n = cartaService.todoDisponible();
        flash.addFlashAttribute("ok", n == 0 ? "Ya estaba todo disponible."
                : (n == 1 ? "1 producto volvió a estar disponible." : n + " productos volvieron a estar disponibles."));
        return volver(tipo(tab, TipoProducto.SHAWARMA));
    }

    private String volver(TipoProducto t) {
        return "redirect:/admin/carta?tab=" + (t == null ? TipoProducto.SHAWARMA : t).name();
    }

    private String volverA(Integer id) {
        try {
            return volver(cartaService.producto(id).getTipo());
        } catch (IllegalArgumentException e) {
            return "redirect:/admin/carta";
        }
    }

    private static TipoProducto tipo(String s, TipoProducto porDefecto) {
        if (s == null || s.isBlank()) return porDefecto;
        try {
            return TipoProducto.valueOf(s.trim());
        } catch (IllegalArgumentException e) {
            return porDefecto;
        }
    }
}
