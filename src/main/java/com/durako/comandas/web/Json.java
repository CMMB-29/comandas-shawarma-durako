package com.durako.comandas.web;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Respuestas JSON cortas para las pantallas que trabajan sin recargar. */
public final class Json {

    private Json() {
    }

    /** Json.ok("numero", 12, "total", total) -> {"ok":true,"numero":12,"total":"19.50"} */
    public static ResponseEntity<String> ok(Object... claveValor) {
        StringBuilder sb = new StringBuilder("{\"ok\":true");
        for (int i = 0; i + 1 < claveValor.length; i += 2) {
            sb.append(',').append(texto(String.valueOf(claveValor[i]))).append(':').append(valor(claveValor[i + 1]));
        }
        return respuesta(200, sb.append('}').toString());
    }

    public static ResponseEntity<String> stocks(java.util.List<com.durako.comandas.carta.Producto> bebidas) {
        return existencias("bebidas", bebidas);
    }

    public static ResponseEntity<String> stockCarta(java.util.List<com.durako.comandas.carta.Producto> productos) {
        return existencias("productos", productos);
    }

    private static ResponseEntity<String> existencias(String campo, java.util.List<com.durako.comandas.carta.Producto> productos) {
        StringBuilder b = new StringBuilder("{\"ok\":true,").append(texto(campo)).append(":[");
        for (var p : productos) {
            if (b.charAt(b.length() - 1) != '[') b.append(',');
            b.append("{\"id\":").append(p.getId()).append(",\"stock\":").append(p.getStock())
                .append(",\"minimo\":").append(p.getStockMinimo()).append(",\"disponible\":").append(p.getDisponible()).append('}');
        }
        return respuesta(200, b.append("]}").toString());
    }

    public static ResponseEntity<String> error(String mensaje) {
        return respuesta(400, "{\"ok\":false,\"error\":" + texto(mensaje == null ? "No se pudo completar." : mensaje) + "}");
    }

    /** Error para la pantalla. Si falta el PIN del administrador, la pantalla lo pide y reintenta. */
    public static ResponseEntity<String> error(IllegalArgumentException e) {
        if (e instanceof com.durako.comandas.ajustes.AutorizacionRequerida) {
            return respuesta(400, "{\"ok\":false,\"pin\":true,\"error\":" + texto(e.getMessage()) + "}");
        }
        return error(e.getMessage());
    }

    private static ResponseEntity<String> respuesta(int estado, String cuerpo) {
        return ResponseEntity.status(estado).contentType(MediaType.APPLICATION_JSON)
                .header("Cache-Control", "no-store").body(cuerpo);
    }

    private static String valor(Object v) {
        if (v == null) return "null";
        if (v instanceof Boolean || v instanceof Integer || v instanceof Long) return v.toString();
        // Los montos van como texto con 2 decimales: "19.50"
        if (v instanceof BigDecimal b) return texto(b.setScale(2, RoundingMode.HALF_UP).toPlainString());
        return texto(v.toString());
    }

    /** Texto como valor JSON (con comillas y escapes). */
    static String texto(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                case '<' -> b.append("\\u003c");
                default -> {
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
                }
            }
        }
        return b.append('"').toString();
    }
}
