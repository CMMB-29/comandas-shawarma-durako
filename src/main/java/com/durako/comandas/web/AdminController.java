package com.durako.comandas.web;

import com.durako.comandas.ajustes.AjustesService;
import com.durako.comandas.pedido.EstadoPedido;
import com.durako.comandas.pedido.Pedido;
import com.durako.comandas.pedido.PedidoService;
import com.durako.comandas.reporte.ExcelVentas;
import com.durako.comandas.reporte.ReporteRango;
import com.durako.comandas.reporte.ReporteService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

/** Inicio del administrador y reporte de ventas. */
@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final ReporteService reporteService;
    private final PedidoService pedidoService;
    private final ExcelVentas excelVentas;
    private final AjustesService ajustes;

    @GetMapping({"", "/"})
    public String raiz() {
        return "redirect:/admin/dashboard";
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        LocalDate hoy = LocalDate.now();
        List<Pedido> pedidos = pedidoService.delDia(hoy);
        String fecha = hoy.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", java.util.Locale.forLanguageTag("es-PE")));
        model.addAttribute("fechaHoy", fecha.substring(0, 1).toUpperCase() + fecha.substring(1));
        model.addAttribute("hoy", reporteService.resumenDelDia(hoy));
        model.addAttribute("ayer", reporteService.resumenDelDia(hoy.minusDays(1)));
        model.addAttribute("top", reporteService.masVendidos(hoy, 5));
        List<Pedido> anteriores = pedidoService.pendientesAnteriores(hoy);
        model.addAttribute("enCocina", pedidos.stream().filter(p -> p.getEstado().isEnCocina()).count());
        model.addAttribute("porEntregar", pedidos.stream().filter(p -> p.getEstado() == EstadoPedido.LISTO).count());
        model.addAttribute("sinCobrar", pedidos.stream().filter(p -> p.getEstado().isActivo() && !p.getPagado()).count());
        model.addAttribute("anteriores", anteriores.size());
        model.addAttribute("ultimos", pedidos.stream().limit(8).toList());
        model.addAttribute("ind", reporteService.indicadores(hoy, hoy));
        // Mini tendencias de los últimos 7 días (hoy incluido) para las cifras de arriba
        var semana = reporteService.reporte(hoy.minusDays(6), hoy).getPorDia();
        model.addAttribute("tendVendido", com.durako.comandas.reporte.Tendencia.de(semana, d -> d.getTotal()));
        model.addAttribute("tendPedidos", com.durako.comandas.reporte.Tendencia.de(semana, d -> java.math.BigDecimal.valueOf(d.getPedidos())));
        model.addAttribute("tendEfectivo", com.durako.comandas.reporte.Tendencia.de(semana, d -> d.getEfectivo()));
        model.addAttribute("tendDigital", com.durako.comandas.reporte.Tendencia.de(semana, d -> d.getDigital()));
        model.addAttribute("pinConfigurado", ajustes.getPinHash() != null);
        return "admin/dashboard";
    }

    @GetMapping("/ventas")
    public String ventas(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                         Model model) {
        LocalDate[] rango = rango(desde, hasta);
        try {
            model.addAttribute("r", reporteService.reporte(rango[0], rango[1]));
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            LocalDate hoy = LocalDate.now();
            model.addAttribute("r", reporteService.reporte(hoy, hoy));
        }
        model.addAttribute("rangos", reporteService.rangosRapidos());
        return "admin/ventas";
    }

    /** Descarga el reporte del rango en Excel. */
    @GetMapping("/ventas/excel")
    public ResponseEntity<byte[]> ventasExcel(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        LocalDate[] rango = rango(desde, hasta);
        ReporteRango r;
        try {
            r = reporteService.reporte(rango[0], rango[1]);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create("/admin/ventas")).build();
        }
        byte[] archivo = excelVentas.generar(r, ajustes.getNombre());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(ExcelVentas.nombreArchivo(r)).build().toString())
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(archivo);
    }

    /** Si no eligen nada: hoy. */
    private static LocalDate[] rango(LocalDate desde, LocalDate hasta) {
        LocalDate hoy = LocalDate.now();
        LocalDate d = desde != null ? desde : (hasta != null ? hasta : hoy);
        LocalDate h = hasta != null ? hasta : (desde != null ? desde : hoy);
        return new LocalDate[]{d, h};
    }
}
