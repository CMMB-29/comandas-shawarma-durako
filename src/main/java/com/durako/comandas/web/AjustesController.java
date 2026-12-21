package com.durako.comandas.web;

import com.durako.comandas.ajustes.AjustesService;
import com.durako.comandas.ajustes.AutorizacionService;
import com.durako.comandas.respaldo.RespaldoService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.nio.file.Path;

/** Admin > Ajustes: datos del negocio, tiempos de la cocina, PIN de supervisor y respaldos. */
@Slf4j
@Controller
@RequestMapping("/admin/ajustes")
@RequiredArgsConstructor
public class AjustesController {

    private final AjustesService ajustes;
    private final RespaldoService respaldoService;
    private final AutorizacionService autorizacion;

    @GetMapping
    public String ajustes(Model model) {
        model.addAttribute("nombre", ajustes.getNombre());
        model.addAttribute("telefono", ajustes.getTelefono());
        model.addAttribute("direccion", ajustes.getDireccion());
        model.addAttribute("costoDelivery", ajustes.getCostoDelivery());
        model.addAttribute("montosDelivery", ajustes.getMontosDeliveryTexto());
        model.addAttribute("minAtencion", ajustes.getMinutosAtencion());
        model.addAttribute("minDemora", ajustes.getMinutosDemora());
        model.addAttribute("hayPin", autorizacion.hayPin());
        model.addAttribute("correoRespaldo", ajustes.getCorreoRespaldo());
        model.addAttribute("servidorCorreo", respaldoService.isServidorCorreo());
        model.addAttribute("archivos", respaldoService.listar());
        model.addAttribute("carpeta", respaldoService.getCarpeta());
        model.addAttribute("horario", respaldoService.getHorario());
        model.addAttribute("conservar", respaldoService.getConservar());
        return "admin/ajustes";
    }

    @PostMapping
    public String guardar(@RequestParam(required = false) String nombre,
                          @RequestParam(required = false) String telefono,
                          @RequestParam(required = false) String direccion,
                          @RequestParam(required = false) String costoDelivery,
                          @RequestParam(required = false) String montosDelivery,
                          @RequestParam(required = false) Integer minAtencion,
                          @RequestParam(required = false) Integer minDemora,
                          RedirectAttributes flash) {
        try {
            ajustes.guardar(nombre, telefono, direccion == null ? "" : direccion, Formulario.decimal(costoDelivery),
                    montosDelivery == null ? "" : montosDelivery, minAtencion, minDemora, null);
            flash.addFlashAttribute("ok", "Ajustes guardados.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/ajustes";
    }

    /** PIN de supervisor para que la caja pueda anular o devolver dinero de pedidos cobrados. */
    @PostMapping("/pin")
    public String pin(@RequestParam(required = false) String pin, @RequestParam(required = false) String confirmar,
                      @RequestParam(required = false) String quitar, RedirectAttributes flash) {
        try {
            if (quitar != null) {
                autorizacion.cambiarPin(null);
                flash.addFlashAttribute("ok", "PIN quitado. Solo el administrador podrá anular pedidos cobrados.");
            } else {
                if (pin == null || !pin.equals(confirmar)) throw new IllegalArgumentException("El PIN y su confirmación no coinciden.");
                if (pin.isBlank()) throw new IllegalArgumentException("Escribe el PIN nuevo.");
                autorizacion.cambiarPin(pin);
                flash.addFlashAttribute("ok", "PIN de supervisor guardado.");
            }
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/ajustes#pin";
    }

    @PostMapping("/correo")
    public String correo(@RequestParam(required = false) String correo, RedirectAttributes flash) {
        try {
            ajustes.guardarCorreoRespaldo(correo);
            flash.addFlashAttribute("ok", correo == null || correo.isBlank()
                    ? "Ya no se enviarán respaldos por correo." : "Correo para respaldos guardado.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/ajustes#respaldos";
    }

    /** Hace un respaldo ahora y lo guarda en la carpeta del servidor (y lo envía por correo si se pide). */
    @PostMapping("/respaldo")
    public String respaldoAhora(@RequestParam(required = false) String enviar, RedirectAttributes flash) {
        try {
            Path archivo = respaldoService.guardarEnCarpeta();
            String texto = "Respaldo guardado: " + archivo.getFileName();
            if (enviar != null) {
                respaldoService.enviarPorCorreo(archivo);
                texto += ". Enviado a " + ajustes.getCorreoRespaldo() + ".";
            }
            flash.addFlashAttribute("ok", texto);
        } catch (Exception e) {
            log.error("No se pudo hacer el respaldo", e);
            flash.addFlashAttribute("error", "No se pudo hacer el respaldo: " + e.getMessage());
        }
        return "redirect:/admin/ajustes#respaldos";
    }

    /** Lee un respaldo de principio a fin y dice si está completo para restaurarlo. */
    @PostMapping("/respaldo/verificar/{nombre}")
    public String verificar(@PathVariable String nombre, RedirectAttributes flash) {
        try {
            var v = respaldoService.verificar(nombre);
            flash.addFlashAttribute(v.completo() ? "ok" : "error", nombre + ": " + v.getResumen());
        } catch (IllegalArgumentException | IOException e) {
            flash.addFlashAttribute("error", "No se pudo leer el respaldo: " + e.getMessage());
        }
        return "redirect:/admin/ajustes#respaldos";
    }

    /** Hace un respaldo y lo descarga directo a este equipo (lo más seguro: guárdalo en Drive). */
    @GetMapping("/respaldo/descargar")
    public void descargarAhora(HttpServletResponse response) throws IOException {
        String nombre = respaldoService.nombreNuevo();
        response.setContentType("application/zip");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(nombre).build().toString());
        respaldoService.escribirZip(response.getOutputStream(), nombre.replace(".zip", ".sql"));
        response.flushBuffer();
    }

    /** Descarga un respaldo guardado. */
    @GetMapping("/respaldo/archivo/{nombre}")
    public ResponseEntity<Resource> archivo(@PathVariable String nombre) {
        try {
            Path p = respaldoService.archivo(nombre);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment().filename(nombre).build().toString())
                    .contentType(MediaType.parseMediaType("application/zip"))
                    .body(new FileSystemResource(p));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
