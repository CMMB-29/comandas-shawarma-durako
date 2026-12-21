package com.durako.comandas.caja;

import com.durako.comandas.reporte.ReporteService;
import com.durako.comandas.usuario.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ComprobanteCierreTest {
    GastoRepository gastos = mock(GastoRepository.class);
    CierreCajaRepository cierres = mock(CierreCajaRepository.class);
    UsuarioRepository usuarios = mock(UsuarioRepository.class);
    ReporteService reportes = mock(ReporteService.class);
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    AperturaCajaRepository aperturas = mock(AperturaCajaRepository.class);
    CierreCajaService servicio = new CierreCajaService(gastos, cierres, usuarios, reportes, jdbc, aperturas);
    @Test void elComprobanteSoloUsaElCierreGuardadoSinRecalcularVentas() {
        var dia = LocalDate.now(); var guardado = new CierreCaja(); guardado.setFecha(dia);
        guardado.setVentasEfectivo(new BigDecimal("50.00")); guardado.setVentasDigitales(new BigDecimal("30.00"));
        when(cierres.findDelDia(dia)).thenReturn(Optional.of(guardado));
        assertSame(guardado, servicio.cierreGuardado(dia));
        assertEquals(new BigDecimal("80.00"), servicio.cierreGuardado(dia).getCobrosNetos());
        verifyNoInteractions(reportes, gastos, jdbc, usuarios);
    }
    @Test void sinCierreGuardadoNoSePuedeEmitirComprobante() {
        when(cierres.findDelDia(any())).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> servicio.cierreGuardado(LocalDate.now()));
        verifyNoInteractions(reportes, gastos, jdbc, usuarios);
    }
    @Test void cerrarConservaElDesgloseYLaSituacionDelMomento() {
        var dia = LocalDate.now(); var usuario = new Usuario(); usuario.setUsername("caja");
        when(usuarios.findByUsername("caja")).thenReturn(Optional.of(usuario));
        when(cierres.findDelDia(dia)).thenReturn(Optional.empty());
        when(cierres.save(any())).thenAnswer(i -> i.getArgument(0));
        var resumen = new ResumenCierre(dia, true, 4, new BigDecimal("100.00"), new BigDecimal("50.00"),
            new BigDecimal("20.00"), new BigDecimal("10.00"), new BigDecimal("20.00"), List.of(), new BigDecimal("5.00"), new BigDecimal("7.00"), null);
        var conResumen = spy(servicio); doReturn(resumen).when(conResumen).resumen(dia);
        CierreCaja c = conResumen.cerrar("Fin de turno", "caja");
        assertEquals(4L, c.getPedidosCobrados()); assertEquals(new BigDecimal("100.00"), c.getTotalVendido());
        assertEquals(new BigDecimal("20.00"), c.getVentasYape()); assertEquals(new BigDecimal("10.00"), c.getVentasPlin());
        assertEquals(new BigDecimal("20.00"), c.getVentasTarjeta()); assertEquals(new BigDecimal("7.00"), c.getDevolucionesPendientes());
        assertEquals(new BigDecimal("45.00"), c.getEsperado());
        assertEquals(new BigDecimal("45.00"), c.getEfectivoNeto());
        assertEquals(new BigDecimal("0.00"), c.getFondoInicial());
        assertNull(c.getContado()); assertNull(c.getDiferencia()); assertFalse(c.isConteoRegistrado());
        assertTrue(c.isDesgloseDigital()); assertNotNull(c.getCerradoEn()); assertSame(usuario, c.getUsuario());
    }
    @ParameterizedTest
    @CsvSource({"0.00, 0.00, 0.00", "0.00, 5.00, -5.00"})
    void cierraSinImportesManualesAunqueNoHayaVentasOLosGastosSuperenElEfectivo(String efectivo, String gasto, String neto) {
        var dia = LocalDate.now(); var usuario = new Usuario();
        when(usuarios.findByUsername("caja")).thenReturn(Optional.of(usuario));
        when(cierres.save(any())).thenAnswer(i -> i.getArgument(0));
        var resumen = new ResumenCierre(dia, true, 0, BigDecimal.ZERO, new BigDecimal(efectivo),
            BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, List.of(), new BigDecimal(gasto), BigDecimal.ZERO, null);
        var conResumen = spy(servicio); doReturn(resumen).when(conResumen).resumen(dia);

        CierreCaja c = conResumen.cerrar(null, "caja");

        assertEquals(new BigDecimal(neto), c.getEfectivoNeto());
        assertEquals(new BigDecimal(neto), c.getEsperado());
        assertNull(c.getContado()); assertNull(c.getDiferencia()); assertNull(c.getObservacion());
        assertFalse(c.isConteoRegistrado()); verify(cierres).save(c);
    }
    @Test void actualizarElCierreGuardaLosMovimientosActualesSinReutilizarElConteoAnterior() {
        var dia = LocalDate.now(); var anterior = new CierreCaja();
        anterior.setFondoInicial(new BigDecimal("10.00")); anterior.setContado(new BigDecimal("55.00"));
        anterior.setDiferencia(BigDecimal.ZERO); assertTrue(anterior.isConteoRegistrado());
        when(cierres.findDelDia(dia)).thenReturn(Optional.of(anterior));
        when(usuarios.findByUsername("caja")).thenReturn(Optional.of(new Usuario()));
        when(cierres.save(any())).thenAnswer(i -> i.getArgument(0));
        var resumen = new ResumenCierre(dia, true, 1, new BigDecimal("30.00"), new BigDecimal("30.00"),
            BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, List.of(), new BigDecimal("5.00"), BigDecimal.ZERO, anterior);
        var conResumen = spy(servicio); doReturn(resumen).when(conResumen).resumen(dia);

        CierreCaja c = conResumen.cerrar("Actualizado", "caja");

        assertSame(anterior, c); assertEquals(new BigDecimal("25.00"), c.getEsperado());
        assertEquals(new BigDecimal("0.00"), c.getFondoInicial());
        assertNull(c.getContado()); assertNull(c.getDiferencia()); assertFalse(c.isConteoRegistrado());
    }
    @Test void cierresAnterioresNoInventanUnDesgloseDigital() {
        var c = new CierreCaja(); c.setVentasEfectivo(new BigDecimal("10.00")); c.setVentasDigitales(new BigDecimal("20.00"));
        assertFalse(c.isDesgloseDigital()); assertNull(c.getTotalVendido()); assertEquals(new BigDecimal("30.00"), c.getCobrosNetos());
    }
}
