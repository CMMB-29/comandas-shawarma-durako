package com.durako.comandas.ajustes;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** Ajustes del negocio que se cambian desde Admin > Ajustes (sin tocar código). */
@Service
@RequiredArgsConstructor
@Transactional
public class AjustesService {

    public static final String NOMBRE = "nombre_negocio";
    public static final String TELEFONO = "telefono";
    public static final String COSTO_DELIVERY = "costo_delivery";
    public static final String MINUTOS_ATENCION = "minutos_atencion";
    public static final String MINUTOS_DEMORA = "minutos_demora";
    public static final String MENSAJE_TICKET = "mensaje_ticket";
    public static final String MONTOS_DELIVERY = "montos_delivery";
    public static final String PIN = "pin_autorizacion";
    public static final String CORREO_RESPALDO = "correo_respaldo";
    public static final String DIRECCION = "direccion_negocio";

    private final AjusteRepository repo;

    @Transactional(readOnly = true)
    public String texto(String clave, String porDefecto) {
        return repo.findById(clave).map(Ajuste::getValor).orElse(porDefecto);
    }

    @Transactional(readOnly = true)
    public String getNombre() {
        return texto(NOMBRE, "Shawarma Durako");
    }

    @Transactional(readOnly = true)
    public String getTelefono() {
        return texto(TELEFONO, "");
    }

    @Transactional(readOnly = true)
    public String getMensajeTicket() {
        return texto(MENSAJE_TICKET, "");
    }

    @Transactional(readOnly = true)
    public String getDireccion() {
        return texto(DIRECCION, "");
    }

    /** Correo que recibe una copia del respaldo de cada noche (vacío = no se envía). */
    @Transactional(readOnly = true)
    public String getCorreoRespaldo() {
        return texto(CORREO_RESPALDO, "");
    }

    /** Botones rápidos del costo de delivery en la caja: "0,2,3,5". */
    @Transactional(readOnly = true)
    public List<BigDecimal> getMontosDelivery() {
        List<BigDecimal> montos = new ArrayList<>();
        for (String parte : texto(MONTOS_DELIVERY, "0,2,3,5").split("[,;\\s]+")) {
            try {
                BigDecimal m = new BigDecimal(parte.trim()).setScale(2, RoundingMode.HALF_UP);
                if (m.signum() >= 0 && m.compareTo(new BigDecimal("99")) <= 0 && !montos.contains(m)) montos.add(m);
            } catch (NumberFormatException e) {
                // se ignora lo que no es número
            }
        }
        return montos.size() > 6 ? montos.subList(0, 6) : montos;
    }

    /** Los montos como texto para el formulario de Ajustes: "0, 2, 3, 5". */
    @Transactional(readOnly = true)
    public String getMontosDeliveryTexto() {
        return String.join(", ", getMontosDelivery().stream().map(m -> m.stripTrailingZeros().toPlainString()).toList());
    }

    /** Hash del PIN de supervisor, o null si no hay. */
    @Transactional(readOnly = true)
    public String getPinHash() {
        String h = texto(PIN, "");
        return h.isBlank() ? null : h;
    }

    public void guardarPinHash(String hash) {
        if (hash == null) repo.deleteById(PIN);
        else poner(PIN, hash);
    }

    public void guardarCorreoRespaldo(String correo) {
        String c = limpio(correo, 120);
        if (!c.isEmpty() && !c.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new IllegalArgumentException("Revisa el correo para los respaldos.");
        }
        poner(CORREO_RESPALDO, c);
    }

    @Transactional(readOnly = true)
    public BigDecimal getCostoDelivery() {
        try {
            return new BigDecimal(texto(COSTO_DELIVERY, "0")).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO.setScale(2);
        }
    }

    /** Minutos de espera en que la comanda se pone amarilla en la cocina. */
    @Transactional(readOnly = true)
    public int getMinutosAtencion() {
        return entero(MINUTOS_ATENCION, 8);
    }

    /** Minutos de espera en que la comanda se pone roja y suena el aviso de demora. */
    @Transactional(readOnly = true)
    public int getMinutosDemora() {
        return Math.max(getMinutosAtencion() + 1, entero(MINUTOS_DEMORA, 15));
    }

    public void guardar(String nombre, String telefono, BigDecimal costoDelivery,
                        Integer minutosAtencion, Integer minutosDemora, String mensajeTicket) {
        guardar(nombre, telefono, null, costoDelivery, null, minutosAtencion, minutosDemora, mensajeTicket);
    }

    public void guardar(String nombre, String telefono, String direccion, BigDecimal costoDelivery, String montosDelivery,
                        Integer minutosAtencion, Integer minutosDemora, String mensajeTicket) {
        String n = limpio(nombre, 60);
        if (n.isEmpty()) throw new IllegalArgumentException("Escribe el nombre del negocio.");
        if (costoDelivery == null || costoDelivery.signum() < 0 || costoDelivery.compareTo(new BigDecimal("99")) > 0) {
            throw new IllegalArgumentException("El delivery debe estar entre S/ 0 y S/ 99.");
        }
        if (minutosAtencion == null || minutosAtencion < 1 || minutosAtencion > 120
                || minutosDemora == null || minutosDemora <= minutosAtencion || minutosDemora > 180) {
            throw new IllegalArgumentException("Revisa los minutos: el aviso rojo debe ser mayor que el amarillo.");
        }
        poner(NOMBRE, n);
        poner(TELEFONO, limpio(telefono, 20));
        poner(COSTO_DELIVERY, costoDelivery.setScale(2, RoundingMode.HALF_UP).toPlainString());
        poner(MINUTOS_ATENCION, String.valueOf(minutosAtencion));
        poner(MINUTOS_DEMORA, String.valueOf(minutosDemora));
        if (mensajeTicket != null) poner(MENSAJE_TICKET, limpio(mensajeTicket, 200));
        if (direccion != null) poner(DIRECCION, limpio(direccion, 120));
        if (montosDelivery != null) {
            String antes = texto(MONTOS_DELIVERY, "0,2,3,5");
            poner(MONTOS_DELIVERY, limpio(montosDelivery, 60));
            if (getMontosDelivery().isEmpty()) {
                poner(MONTOS_DELIVERY, antes);
                throw new IllegalArgumentException("Escribe los montos rápidos de delivery separados por comas, por ejemplo: 0, 2, 3, 5.");
            }
        }
    }

    private void poner(String clave, String valor) {
        repo.save(new Ajuste(clave, valor));
    }

    private int entero(String clave, int porDefecto) {
        try {
            return Integer.parseInt(texto(clave, String.valueOf(porDefecto)).trim());
        } catch (NumberFormatException e) {
            return porDefecto;
        }
    }

    private static String limpio(String s, int max) {
        String t = s == null ? "" : s.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }
}
