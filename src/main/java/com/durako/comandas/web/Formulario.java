package com.durako.comandas.web;

import com.durako.comandas.ajustes.Autorizacion;
import com.durako.comandas.pago.MetodoPago;
import com.durako.comandas.pedido.DatosPedido;
import com.durako.comandas.pedido.Descuento;
import com.durako.comandas.pedido.LineaNueva;
import com.durako.comandas.pedido.TipoPedido;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

/**
 * Lectura de lo que mandan las pantallas de caja y mozo (un solo lugar para las dos).
 * Nada de lo que llega aquí se acepta sin que el servicio lo vuelva a validar.
 */
public final class Formulario {

    /** Campos que no forman parte de la "huella" de una operación repetible. */
    private static final Set<String> FUERA_DE_HUELLA = Set.of("_csrf", "operacion", "pin");

    private Formulario() {
    }

    /** El pedido nuevo completo: tipo, cliente, delivery, líneas y descuento. */
    public static DatosPedido datosPedido(HttpServletRequest req) {
        return new DatosPedido(
                tipo(req.getParameter("tipo")),
                req.getParameter("cliente"),
                req.getParameter("telefono"),
                req.getParameter("direccion"),
                req.getParameter("nota"),
                decimal(req.getParameter("costoDelivery")),
                lineas(req),
                descuento(req));
    }

    /** Descuento: descuentoTipo (MONTO o PORCENTAJE), descuentoValor y descuentoMotivo. null si no hay. */
    public static Descuento descuento(HttpServletRequest req) {
        BigDecimal valor = decimal(req.getParameter("descuentoValor"));
        String tipo = req.getParameter("descuentoTipo");
        if (valor == null && (tipo == null || tipo.isBlank())) return null;
        Descuento.Tipo t;
        try {
            t = tipo == null || tipo.isBlank() ? Descuento.Tipo.MONTO : Descuento.Tipo.valueOf(tipo.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Elige si el descuento es en soles o en porcentaje.");
        }
        return new Descuento(t, valor == null ? BigDecimal.ZERO : valor, req.getParameter("descuentoMotivo"));
    }

    /** Quién pide la acción y el PIN de supervisor que escribió (si escribió uno). */
    public static Autorizacion autorizacion(Authentication auth, HttpServletRequest req) {
        return new Autorizacion(DatosComunes.esAdmin(auth), req.getParameter("pin"));
    }

    /** Identifica una operación repetible: usuario, ruta y campos (sin token, clave ni PIN). */
    public static String contenido(HttpServletRequest req) {
        var campos = new TreeMap<String, List<String>>();
        req.getParameterMap().forEach((k, v) -> {
            if (!FUERA_DE_HUELLA.contains(k)) campos.put(k, Arrays.asList(v));
        });
        return req.getUserPrincipal().getName() + "|" + req.getRequestURI() + "|" + campos;
    }

    /**
     * Cada línea viene en listas alineadas:
     * producto, cantidad, adicionales ("3,5"), salsas ("10,12"), sin ("lechuga|papas al hilo"), notaLinea.
     */
    public static List<LineaNueva> lineas(HttpServletRequest req) {
        String[] productos = req.getParameterValues("producto");
        int n = productos == null ? 0 : productos.length;
        String[] cantidades = req.getParameterValues("cantidad");
        String[] adicionales = req.getParameterValues("adicionales");
        String[] salsas = req.getParameterValues("salsas");
        String[] sin = req.getParameterValues("sin");
        String[] notas = req.getParameterValues("notaLinea");
        List<LineaNueva> lineas = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Integer producto = entero(productos[i]);
            Integer cantidad = entero(en(cantidades, i));
            lineas.add(new LineaNueva(producto, cantidad == null ? 1 : cantidad,
                    ids(en(adicionales, i)), ids(en(salsas, i)), textos(en(sin, i)), en(notas, i)));
        }
        return lineas;
    }

    private static String en(String[] valores, int i) {
        return valores == null || i >= valores.length ? null : valores[i];
    }

    public static Integer entero(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return Integer.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** "3,5,7" -> [3, 5, 7] */
    private static List<Integer> ids(String s) {
        List<Integer> lista = new ArrayList<>();
        if (s == null || s.isBlank()) return lista;
        for (String parte : s.split(",")) {
            Integer id = entero(parte);
            if (id != null) lista.add(id);
        }
        return lista;
    }

    /** "lechuga|papas al hilo" -> ["lechuga", "papas al hilo"] */
    private static List<String> textos(String s) {
        if (s == null || s.isBlank()) return List.of();
        return Arrays.stream(s.split("\\|")).map(String::trim).filter(t -> !t.isEmpty()).toList();
    }

    public static TipoPedido tipo(String s) {
        try {
            return s == null || s.isBlank() ? TipoPedido.LLEVAR : TipoPedido.valueOf(s.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Elige si es para comer aquí, para llevar o delivery.");
        }
    }

    public static MetodoPago metodo(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return MetodoPago.valueOf(s.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Elige cómo paga.");
        }
    }

    public static BigDecimal decimal(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return new BigDecimal(s.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Revisa el monto: \"" + s.trim() + "\" no es un número.");
        }
    }
}
