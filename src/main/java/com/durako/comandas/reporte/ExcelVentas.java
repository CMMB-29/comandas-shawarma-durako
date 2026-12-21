package com.durako.comandas.reporte;

import com.durako.comandas.caja.Gasto;
import com.durako.comandas.pedido.Pedido;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** El reporte de ventas en Excel, con los colores de Durako. */
@Component
public class ExcelVentas {

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    public byte[] generar(ReporteRango r, String negocio) {
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Estilos e = new Estilos(libro);
            hojaResumen(libro, e, r, negocio);
            hojaPorDia(libro, e, r);
            hojaProductos(libro, e, "Shawarmas y bebidas", r.getMasVendidos());
            hojaProductos(libro, e, "Adicionales y salsas", r.getExtras());
            hojaPedidos(libro, e, r);
            hojaGastos(libro, e, r);
            hojaPorHora(libro, e, r);
            hojaPorPersona(libro, e, r);
            hojaControl(libro, e, r);
            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo generar el Excel.", ex);
        }
    }

    // ---------------- Hojas ----------------

    private void hojaResumen(Workbook libro, Estilos e, ReporteRango r, String negocio) {
        Sheet h = libro.createSheet("Resumen");
        anchos(h, 32, 18);
        Row t = h.createRow(0);
        celda(t, 0, negocio + ": reporte de ventas", e.titulo);
        h.addMergedRegion(new CellRangeAddress(0, 0, 0, 1));
        celda(h.createRow(1), 0, "Del " + r.getDesde().format(DIA) + " al " + r.getHasta().format(DIA)
                + " (" + r.getDias() + (r.getDias() == 1 ? " día)" : " días)"), e.subtitulo);

        ResumenDia v = r.getResumen();
        int f = 3;
        f = fila(h, f, "Total vendido", v.getTotal(), e, true);
        f = filaNumero(h, f, "Pedidos cobrados", v.getPedidos(), e);
        f = fila(h, f, "Promedio por pedido", v.getTicketPromedio(), e, false);
        f = fila(h, f, "Promedio por día con ventas", r.getPromedioDiario(), e, false);
        f++;
        f = fila(h, f, "Efectivo", v.getEfectivo(), e, false);
        f = fila(h, f, "Yape", v.getYape(), e, false);
        f = fila(h, f, "Plin", v.getPlin(), e, false);
        f = fila(h, f, "Tarjeta", v.getTarjeta(), e, false);
        f++;
        for (VentaPorTipo t2 : r.getPorTipo()) {
            f = filaNumero(h, f, "Pedidos " + t2.getTipo().getEtiqueta().toLowerCase(), t2.getPedidos(), e);
        }
        f++;
        f = fila(h, f, "Descuentos y cortesías", r.getIndicadores().getTotalDescuentos(), e, false);
        f = filaNumero(h, f, "Pedidos anulados", r.getIndicadores().getAnulaciones().size(), e);
        f = fila(h, f, "Dinero devuelto", r.getIndicadores().getTotalDevuelto(), e, false);
        f++;
        f = fila(h, f, "Gastos de caja", r.getTotalGastos(), e, false);
        f = fila(h, f, "Vendido menos gastos", r.getNeto(), e, true);
        if (r.getMejorDia() != null) {
            f++;
            Row m = h.createRow(f);
            celda(m, 0, "Mejor día", e.texto);
            celda(m, 1, r.getMejorDia().getDiaSemana() + " " + r.getMejorDia().getFecha().format(DIA), e.texto);
        }
    }

    private void hojaPorDia(Workbook libro, Estilos e, ReporteRango r) {
        Sheet h = libro.createSheet("Por día");
        anchos(h, 12, 12, 10, 14, 14, 18, 14, 16);
        encabezado(h, e, "Fecha", "Día", "Pedidos", "Vendido", "Efectivo", "Yape/Plin/Tarjeta", "Gastos", "Vendido - gastos");
        int f = 1;
        for (VentaDia d : r.getPorDia()) {
            Row row = h.createRow(f++);
            Cell c = row.createCell(0);
            c.setCellValue(d.getFecha());
            c.setCellStyle(e.fecha);
            celda(row, 1, d.getDiaSemana(), e.texto);
            numero(row, 2, d.getPedidos(), e.entero);
            soles(row, 3, d.getTotal(), e.soles);
            soles(row, 4, d.getEfectivo(), e.soles);
            soles(row, 5, d.getDigital(), e.soles);
            soles(row, 6, d.getGastos(), e.soles);
            soles(row, 7, d.getNeto(), e.soles);
        }
        // Fila de totales con fórmulas, para que Excel las recalcule si editan algo
        Row tot = h.createRow(f);
        celda(tot, 0, "Total", e.totalTexto);
        celda(tot, 1, "", e.totalTexto);
        int ultima = f;
        formula(tot, 2, "SUM(C2:C" + ultima + ")", e.totalEntero);
        for (int col = 3; col <= 7; col++) {
            String letra = String.valueOf((char) ('A' + col));
            formula(tot, col, "SUM(" + letra + "2:" + letra + ultima + ")", e.totalSoles);
        }
        h.createFreezePane(0, 1);
        h.setAutoFilter(new CellRangeAddress(0, f - 1, 0, 7));
    }

    private void hojaProductos(Workbook libro, Estilos e, String nombre, List<ProductoVendido> lista) {
        Sheet h = libro.createSheet(nombre);
        anchos(h, 8, 34, 16, 12, 14);
        encabezado(h, e, "Puesto", "Producto", "Tipo", "Cantidad", "Vendido");
        int f = 1;
        for (ProductoVendido p : lista) {
            Row row = h.createRow(f);
            numero(row, 0, f, e.entero);
            celda(row, 1, p.getNombre(), e.texto);
            celda(row, 2, p.getTipo().getSingular(), e.texto);
            numero(row, 3, p.getCantidad(), e.entero);
            soles(row, 4, p.getTotal(), e.soles);
            f++;
        }
        h.createFreezePane(0, 1);
        if (f > 1) h.setAutoFilter(new CellRangeAddress(0, f - 1, 0, 4));
    }

    private void hojaPedidos(Workbook libro, Estilos e, ReporteRango r) {
        Sheet h = libro.createSheet("Pedidos");
        anchos(h, 12, 8, 8, 14, 22, 60, 12, 12, 12, 20);
        encabezado(h, e, "Fecha", "N°", "Hora", "Tipo", "Cliente", "Pedido", "Delivery", "Total", "Descuento", "Tomó");
        int f = 1;
        for (Pedido p : r.getPedidos()) {
            Row row = h.createRow(f++);
            Cell c = row.createCell(0);
            c.setCellValue(p.getFecha());
            c.setCellStyle(e.fecha);
            numero(row, 1, p.getNumero(), e.entero);
            celda(row, 2, p.getCreadoEn().format(HORA), e.texto);
            celda(row, 3, p.getTipo().getEtiqueta(), e.texto);
            celda(row, 4, p.getCliente() == null ? "" : p.getCliente(), e.texto);
            celda(row, 5, p.getResumen(), e.texto);
            soles(row, 6, p.getCostoDelivery(), e.soles);
            soles(row, 7, p.getTotal(), e.soles);
            soles(row, 8, p.getDescuento(), e.soles);
            celda(row, 9, p.getUsuario().getNombre(), e.texto);
        }
        h.createFreezePane(0, 1);
        if (f > 1) h.setAutoFilter(new CellRangeAddress(0, f - 1, 0, 9));
    }

    private void hojaGastos(Workbook libro, Estilos e, ReporteRango r) {
        Sheet h = libro.createSheet("Gastos");
        anchos(h, 12, 44, 14, 20);
        encabezado(h, e, "Fecha", "Descripción", "Monto", "Registró");
        int f = 1;
        for (Gasto g : r.getGastos()) {
            Row row = h.createRow(f++);
            Cell c = row.createCell(0);
            c.setCellValue(g.getFecha());
            c.setCellStyle(e.fecha);
            celda(row, 1, g.getDescripcion(), e.texto);
            soles(row, 2, g.getMonto(), e.soles);
            celda(row, 3, g.getUsuario().getNombre(), e.texto);
        }
        if (f > 1) {
            Row tot = h.createRow(f);
            celda(tot, 0, "Total", e.totalTexto);
            celda(tot, 1, "", e.totalTexto);
            formula(tot, 2, "SUM(C2:C" + f + ")", e.totalSoles);
        }
        h.createFreezePane(0, 1);
    }

    private void hojaPorHora(Workbook libro, Estilos e, ReporteRango r) {
        Sheet h = libro.createSheet("Por hora");
        anchos(h, 10, 10, 14);
        encabezado(h, e, "Hora", "Pedidos", "Vendido");
        int f = 1;
        for (Indicadores.VentaHora v : r.getIndicadores().getPorHora()) {
            Row row = h.createRow(f++);
            celda(row, 0, v.getEtiqueta(), e.texto);
            numero(row, 1, v.getPedidos(), e.entero);
            soles(row, 2, v.getTotal(), e.soles);
        }
        h.createFreezePane(0, 1);
    }

    private void hojaPorPersona(Workbook libro, Estilos e, ReporteRango r) {
        Sheet h = libro.createSheet("Por persona");
        anchos(h, 26, 10, 14, 16, 14, 12);
        encabezado(h, e, "Tomó el pedido", "Pedidos", "Vendido", "Promedio");
        int f = 1;
        for (Indicadores.VentaUsuario u : r.getIndicadores().getPorUsuario()) {
            Row row = h.createRow(f++);
            celda(row, 0, u.getNombre(), e.texto);
            numero(row, 1, u.getPedidos(), e.entero);
            soles(row, 2, u.getTotal(), e.soles);
            soles(row, 3, u.getPromedio(), e.soles);
        }
        Indicadores.Cocina c = r.getIndicadores().getCocina();
        f++;
        celda(h.createRow(f++), 0, "Cocina", e.totalTexto);
        filaNumero(h, f++, "Pedidos medidos", c.getMedidos(), e);
        filaNumero(h, f++, "Minutos promedio hasta listo", c.getPromedioMinutos(), e);
        filaNumero(h, f++, "Minutos del más lento", c.getMaximoMinutos(), e);
        filaNumero(h, f++, "Pasaron los " + c.getMinutosDemora() + " min", c.getDemorados(), e);
        if (!r.getIndicadores().getTiemposProducto().isEmpty()) {
            f++;
            celda(h.createRow(f++), 0, "Tiempo de cocina por shawarma", e.totalTexto);
            filaEncabezado(h, f++, e, "Shawarma", "Pedidos", "Min promedio", "Min preparación", "Min más lento", "% a tiempo");
            for (TiempoProducto t : r.getIndicadores().getTiemposProducto()) {
                Row row = h.createRow(f++);
                celda(row, 0, t.getNombre(), e.texto);
                numero(row, 1, t.getPedidos(), e.entero);
                numero(row, 2, t.getPromedioMinutos(), e.entero);
                numero(row, 3, t.getPreparacionMinutos(), e.entero);
                numero(row, 4, t.getMaximoMinutos(), e.entero);
                numero(row, 5, t.getPorcentajeATiempo(), e.entero);
            }
        }
        h.createFreezePane(0, 1);
    }

    private void hojaControl(Workbook libro, Estilos e, ReporteRango r) {
        Sheet h = libro.createSheet("Control");
        anchos(h, 12, 8, 14, 14, 40, 16, 18);
        Indicadores ind = r.getIndicadores();
        int f = 0;
        celda(h.createRow(f++), 0, "Anulaciones", e.titulo);
        filaEncabezado(h, f++, e, "Fecha", "N°", "Total", "Cobrado", "Motivo", "Anuló", "Autorizó");
        for (Indicadores.Anulacion a : ind.getAnulaciones()) {
            Row row = h.createRow(f++);
            fecha(row, 0, a.getFecha(), e);
            numero(row, 1, a.getNumero(), e.entero);
            soles(row, 2, a.getTotal(), e.soles);
            soles(row, 3, a.getCobrado(), e.soles);
            celda(row, 4, a.getMotivo() == null ? "" : a.getMotivo(), e.texto);
            celda(row, 5, a.getAnuladoPor() == null ? "" : a.getAnuladoPor(), e.texto);
            celda(row, 6, a.getAutorizadoPor() == null ? "" : a.getAutorizadoPor(), e.texto);
        }
        f++;
        celda(h.createRow(f++), 0, "Descuentos y cortesías", e.titulo);
        filaEncabezado(h, f++, e, "Fecha", "N°", "Subtotal", "Descuento", "Motivo", "Aplicó", "");
        for (Indicadores.DescuentoAplicado d : ind.getDescuentos()) {
            Row row = h.createRow(f++);
            fecha(row, 0, d.getFecha(), e);
            numero(row, 1, d.getNumero(), e.entero);
            soles(row, 2, d.getSubtotal(), e.soles);
            soles(row, 3, d.getDescuento(), e.soles);
            celda(row, 4, d.getMotivo() == null ? "" : d.getMotivo(), e.texto);
            celda(row, 5, d.getAplicadoPor() == null ? "" : d.getAplicadoPor(), e.texto);
        }
        f++;
        celda(h.createRow(f++), 0, "Devoluciones confirmadas", e.titulo);
        filaEncabezado(h, f++, e, "Fecha", "N°", "Monto", "Medio", "Confirmó", "", "");
        for (Indicadores.DevolucionHecha d : ind.getDevoluciones()) {
            Row row = h.createRow(f++);
            fecha(row, 0, d.getFecha(), e);
            numero(row, 1, d.getNumero(), e.entero);
            soles(row, 2, d.getMonto(), e.soles);
            celda(row, 3, d.getMetodo(), e.texto);
            celda(row, 4, d.getUsuario(), e.texto);
        }
    }

    private static void filaEncabezado(Sheet h, int f, Estilos e, String... titulos) {
        Row row = h.createRow(f);
        for (int i = 0; i < titulos.length; i++) celda(row, i, titulos[i], e.encabezado);
    }

    private static void fecha(Row row, int col, java.time.LocalDate valor, Estilos e) {
        Cell c = row.createCell(col);
        if (valor != null) c.setCellValue(valor);
        c.setCellStyle(e.fecha);
    }

    // ---------------- Ayudas ----------------

    private static int fila(Sheet h, int f, String nombre, BigDecimal valor, Estilos e, boolean resaltar) {
        Row row = h.createRow(f);
        celda(row, 0, nombre, resaltar ? e.totalTexto : e.texto);
        soles(row, 1, valor, resaltar ? e.totalSoles : e.soles);
        return f + 1;
    }

    private static int filaNumero(Sheet h, int f, String nombre, long valor, Estilos e) {
        Row row = h.createRow(f);
        celda(row, 0, nombre, e.texto);
        numero(row, 1, valor, e.entero);
        return f + 1;
    }

    private static void encabezado(Sheet h, Estilos e, String... titulos) {
        Row row = h.createRow(0);
        row.setHeightInPoints(22);
        for (int i = 0; i < titulos.length; i++) {
            celda(row, i, titulos[i], e.encabezado);
        }
    }

    /** Anchos en caracteres (no se usa autoSize: en servidores sin fuentes falla). */
    private static void anchos(Sheet h, int... caracteres) {
        for (int i = 0; i < caracteres.length; i++) {
            h.setColumnWidth(i, caracteres[i] * 256 + 256);
        }
    }

    private static void celda(Row row, int col, String valor, CellStyle estilo) {
        Cell c = row.createCell(col);
        c.setCellValue(valor);
        c.setCellStyle(estilo);
    }

    private static void numero(Row row, int col, long valor, CellStyle estilo) {
        Cell c = row.createCell(col);
        c.setCellValue(valor);
        c.setCellStyle(estilo);
    }

    private static void soles(Row row, int col, BigDecimal valor, CellStyle estilo) {
        Cell c = row.createCell(col);
        c.setCellValue(valor == null ? 0 : valor.doubleValue());
        c.setCellStyle(estilo);
    }

    private static void formula(Row row, int col, String formula, CellStyle estilo) {
        Cell c = row.createCell(col);
        c.setCellFormula(formula);
        c.setCellStyle(estilo);
    }

    /** Estilos con los colores de Durako: amarillo y negro. */
    private static class Estilos {
        final CellStyle titulo, subtitulo, encabezado, texto, entero, soles, fecha, totalTexto, totalSoles, totalEntero;

        Estilos(XSSFWorkbook libro) {
            DataFormat formato = libro.createDataFormat();
            short fSoles = formato.getFormat("\"S/\" #,##0.00");
            short fEntero = formato.getFormat("0");
            short fFecha = formato.getFormat("dd/mm/yyyy");

            Font negrita = libro.createFont();
            negrita.setBold(true);
            Font grande = libro.createFont();
            grande.setBold(true);
            grande.setFontHeightInPoints((short) 16);
            Font gris = libro.createFont();
            gris.setItalic(true);
            gris.setColor(IndexedColors.GREY_50_PERCENT.getIndex());

            titulo = libro.createCellStyle();
            titulo.setFont(grande);
            subtitulo = libro.createCellStyle();
            subtitulo.setFont(gris);

            XSSFCellStyle cab = libro.createCellStyle();
            cab.setFont(negrita);
            cab.setFillForegroundColor(new XSSFColor(new byte[]{(byte) 0xff, (byte) 0xc1, (byte) 0x16}, null));
            cab.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            cab.setVerticalAlignment(VerticalAlignment.CENTER);
            cab.setBorderBottom(BorderStyle.THIN);
            encabezado = cab;

            texto = libro.createCellStyle();
            entero = libro.createCellStyle();
            entero.setDataFormat(fEntero);
            soles = libro.createCellStyle();
            soles.setDataFormat(fSoles);
            fecha = libro.createCellStyle();
            fecha.setDataFormat(fFecha);
            fecha.setAlignment(HorizontalAlignment.LEFT);

            XSSFColor claro = new XSSFColor(new byte[]{(byte) 0xff, (byte) 0xf0, (byte) 0xc2}, null);
            totalTexto = conFondo(libro, claro, negrita, (short) 0);
            totalSoles = conFondo(libro, claro, negrita, fSoles);
            totalEntero = conFondo(libro, claro, negrita, fEntero);
        }

        private static CellStyle conFondo(XSSFWorkbook libro, XSSFColor color, Font fuente, short formato) {
            XSSFCellStyle s = libro.createCellStyle();
            s.setFont(fuente);
            s.setFillForegroundColor(color);
            s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            s.setBorderTop(BorderStyle.THIN);
            if (formato != 0) s.setDataFormat(formato);
            return s;
        }
    }

    /** Nombre del archivo: durako-ventas-2026-11-01-al-2026-11-30.xlsx */
    public static String nombreArchivo(ReporteRango r) {
        return r.getDesde().equals(r.getHasta())
                ? "durako-ventas-" + r.getDesde() + ".xlsx"
                : "durako-ventas-" + r.getDesde() + "-al-" + r.getHasta() + ".xlsx";
    }
}
