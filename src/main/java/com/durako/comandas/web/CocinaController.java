package com.durako.comandas.web;

import com.durako.comandas.ajustes.AjustesService;
import com.durako.comandas.pedido.Pedido;
import com.durako.comandas.pedido.PedidoDetalle;
import com.durako.comandas.pedido.PedidoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** KDS: la pantalla de la cocina, en vivo. */
@Controller
@RequestMapping("/cocina")
@RequiredArgsConstructor
public class CocinaController {

    private final PedidoService pedidoService;
    private final AjustesService ajustes;

    @GetMapping({"", "/"})
    public String kds(Model model) {
        llenar(model);
        return "cocina/kds";
    }

    /** Solo las comandas, para refrescar en tiempo real. */
    @GetMapping("/lista")
    public String lista(Model model) {
        llenar(model);
        return "cocina/kds :: lista";
    }

    private void llenar(Model model) {
        java.util.List<com.durako.comandas.pedido.Pedido> pedidos = pedidoService.enCocina();
        model.addAttribute("pedidos", pedidos);
        // Shawarmas que todavía faltan hacer (las líneas marcadas como hechas no cuentan)
        model.addAttribute("porHacer", pedidos.stream().flatMap(p -> p.getShawarmas().stream())
                .filter(d -> !d.getHecho()).mapToInt(PedidoDetalle::getCantidad).sum());
        // Vista de producción: cuántos de cada shawarma faltan, del más pedido al menos pedido
        java.util.Map<String, Integer> porProducto = new java.util.LinkedHashMap<>();
        pedidos.stream().flatMap(p -> p.getShawarmas().stream()).filter(d -> !d.getHecho())
                .forEach(d -> porProducto.merge(d.getNombre(), d.getCantidad(), Integer::sum));
        model.addAttribute("porProducto", porProducto.entrySet().stream()
                .sorted(java.util.Map.Entry.<String, Integer>comparingByValue().reversed()).toList());
        model.addAttribute("listos", pedidoService.listosRecientes());
        model.addAttribute("minAtencion", ajustes.getMinutosAtencion());
        model.addAttribute("minDemora", ajustes.getMinutosDemora());
    }

    @PostMapping("/pedido/{id}/empezar")
    public ResponseEntity<String> empezar(@PathVariable Integer id) {
        try {
            Pedido p = pedidoService.empezar(id);
            return Json.ok("numero", p.getNumero());
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    @PostMapping("/pedido/{id}/listo")
    public ResponseEntity<String> listo(@PathVariable Integer id, @RequestParam(required = false) Long revision) {
        try {
            Pedido p = pedidoService.listo(id, revision);
            return Json.ok("numero", p.getNumero());
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    @PostMapping("/pedido/{id}/regresar")
    public ResponseEntity<String> regresar(@PathVariable Integer id) {
        try {
            Pedido p = pedidoService.regresarACocina(id);
            return Json.ok("numero", p.getNumero());
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }

    @PostMapping("/pedido/{id}/confirmar-cambio")
    public ResponseEntity<String> confirmarCambio(@PathVariable Integer id, @RequestParam Long revision) {
        try {
            pedidoService.confirmarCambio(id, revision);
            return Json.ok();
        } catch (IllegalArgumentException e) { return Json.error(e); }
    }

    @PostMapping("/linea/{id}/hecho")
    public ResponseEntity<String> hecho(@PathVariable Integer id, @RequestParam(required = false) Long revision, @RequestParam(required = false) Boolean hecho) {
        try {
            PedidoDetalle d = pedidoService.marcarHecho(id, revision, hecho);
            return Json.ok("hecho", d.getHecho());
        } catch (IllegalArgumentException e) {
            return Json.error(e);
        }
    }
}
