package com.durako.comandas.reporte;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Mini gráfico de los últimos días (una línea y un punto al final) para las cifras del Inicio.
 * Los puntos se calculan aquí para dibujarlos con SVG en la plantilla, sin librerías.
 */
public class Tendencia {

    public static final int ANCHO = 120;
    public static final int ALTO = 32;
    private static final double MARGEN = 5;

    private final List<BigDecimal> valores;
    private final List<LocalDate> dias;

    public Tendencia(List<LocalDate> dias, List<BigDecimal> valores) {
        this.dias = dias;
        this.valores = valores;
    }

    private BigDecimal maximo() {
        return valores.stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
    }

    private double x(int i) {
        return valores.size() <= 1 ? ANCHO / 2.0 : MARGEN + i * (ANCHO - 2 * MARGEN) / (valores.size() - 1);
    }

    /** La línea va de 0 (abajo) al máximo de la semana (arriba). */
    private double y(int i) {
        BigDecimal max = maximo();
        double proporcion = max.signum() == 0 ? 0 : valores.get(i).divide(max, 4, RoundingMode.HALF_UP).doubleValue();
        return ALTO - MARGEN - proporcion * (ALTO - 2 * MARGEN);
    }

    /** "5.0,27.0 23.3,12.5 ..." para el atributo points de una polyline. */
    public String getPuntos() {
        List<String> p = new ArrayList<>();
        for (int i = 0; i < valores.size(); i++) p.add(f(x(i)) + "," + f(y(i)));
        return String.join(" ", p);
    }

    /** El área bajo la línea (relleno suave). */
    public String getArea() {
        if (valores.isEmpty()) return "";
        return f(x(0)) + "," + (ALTO - MARGEN) + " " + getPuntos() + " " + f(x(valores.size() - 1)) + "," + (ALTO - MARGEN);
    }

    public String getFinX() { return valores.isEmpty() ? "0" : f(x(valores.size() - 1)); }

    public String getFinY() { return valores.isEmpty() ? "0" : f(y(valores.size() - 1)); }

    public boolean isConDatos() {
        return valores.stream().anyMatch(v -> v.signum() > 0);
    }

    /** Texto para lectores de pantalla y para el título al pasar el mouse. */
    public String getDescripcion() {
        if (valores.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("Últimos " + valores.size() + " días: ");
        for (int i = 0; i < valores.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(dias.get(i).getDayOfMonth()).append("/").append(dias.get(i).getMonthValue())
              .append(" ").append(valores.get(i).stripTrailingZeros().toPlainString());
        }
        return sb.toString();
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }

    /** Tendencias de la semana a partir del reporte por día. */
    public static Tendencia de(List<VentaDia> porDia, java.util.function.Function<VentaDia, BigDecimal> valor) {
        return new Tendencia(porDia.stream().map(VentaDia::getFecha).toList(), porDia.stream().map(valor).toList());
    }
}
