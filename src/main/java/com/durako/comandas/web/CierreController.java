package com.durako.comandas.web;

import com.durako.comandas.caja.CierreCajaService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

/** Apertura, gastos del día y cierre de caja. */
@Controller
@RequestMapping("/caja/cierre")
@RequiredArgsConstructor
public class CierreController {

    private final CierreCajaService cierreService;

    @GetMapping
    public String cierre(@RequestParam(required = false)
                         @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                         Model model) {
        LocalDate dia = fecha != null && !fecha.isAfter(LocalDate.now()) ? fecha : LocalDate.now();
        model.addAttribute("r", cierreService.resumen(dia));
        model.addAttribute("ultimos", cierreService.ultimosCierres(30));
        return "caja/cierre";
    }

    @GetMapping("/ticket")
    public String comprobante(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                              @RequestParam(defaultValue = "ticket") String formato, Model model) {
        LocalDate dia = fecha == null ? LocalDate.now() : fecha;
        try {
            model.addAttribute("cierre", cierreService.cierreGuardado(dia));
            model.addAttribute("formato", "pdf".equals(formato) ? "pdf" : "ticket");
            return "caja/cierre-ticket";
        } catch (IllegalArgumentException e) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, e.getMessage());
        }
    }

    /** Con cuánto sencillo empieza la caja hoy. */
    @PostMapping("/apertura")
    public String abrir(@RequestParam(required = false) String fondo, Authentication auth, RedirectAttributes flash) {
        try {
            cierreService.abrir(Formulario.decimal(fondo), auth.getName());
            flash.addFlashAttribute("ok", "Caja abierta. El fondo inicial se suma a lo que debe haber al cerrar.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/caja/cierre";
    }

    @PostMapping("/gasto")
    public String agregarGasto(@RequestParam(required = false) String descripcion,
                               @RequestParam(required = false) String monto,
                               Authentication auth, RedirectAttributes flash) {
        try {
            cierreService.agregarGasto(descripcion, Formulario.decimal(monto), auth.getName());
            flash.addFlashAttribute("ok", "Gasto registrado.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/caja/cierre#gastos";
    }

    @PostMapping("/gasto/{id}/eliminar")
    public String eliminarGasto(@PathVariable Integer id, RedirectAttributes flash) {
        try {
            cierreService.eliminarGasto(id);
            flash.addFlashAttribute("ok", "Gasto quitado.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/caja/cierre#gastos";
    }

    @PostMapping
    public String cerrar(@RequestParam(required = false) String observacion,
                         @RequestParam(required = false) String contado,
                         Authentication auth, RedirectAttributes flash) {
        try {
            var c = cierreService.cerrar(observacion, Formulario.decimal(contado), auth.getName());
            String resultado = c == null || c.getDiferencia() == null ? "" : (c.getDiferencia().signum() == 0 ? " La caja cuadra."
                    : (c.getDiferencia().signum() < 0 ? " Falta S/ " : " Sobra S/ ") + c.getDiferencia().abs().toPlainString() + ".");
            flash.addFlashAttribute("ok", "Cierre guardado." + resultado + " Ya puedes imprimir el ticket final o guardarlo como PDF.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            flash.addFlashAttribute("contadoEscrito", contado);
            flash.addFlashAttribute("observacionEscrita", observacion);
        }
        return "redirect:/caja/cierre";
    }
}
