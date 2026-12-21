package com.durako.comandas.web;

import com.durako.comandas.ajustes.AjustesService;
import com.durako.comandas.carta.CartaService;
import com.durako.comandas.pago.*;
import com.durako.comandas.pedido.*;
import com.durako.comandas.usuario.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MozoControllerTest {
    PedidoService pedidos = mock(PedidoService.class); CajaService caja = mock(CajaService.class);
    UsuarioService usuarios = mock(UsuarioService.class); HistorialService historial = mock(HistorialService.class);
    OperacionService operaciones = mock(OperacionService.class);
    MozoController controlador = new MozoController(mock(CartaService.class), pedidos, caja, usuarios,
        mock(AjustesService.class), operaciones, historial);
    UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("mozo", "", List.of(new SimpleGrantedAuthority("ROLE_MOZO")));
    MockHttpServletRequest req;
    Pedido pedido;
    @BeforeEach void preparar() {
        req = new MockHttpServletRequest(); req.setUserPrincipal(auth); req.setRequestURI("/mozo/pedido");
        req.addParameter("operacion", "12345678-1234-4234-8234-123456789abc");
        pedido = new Pedido(); pedido.setId(7); pedido.setNumero(3); pedido.setTotal(new BigDecimal("15.00"));
        when(operaciones.ejecutar(anyString(), anyString(), any())).thenAnswer(i -> ((Supplier<?>) i.getArgument(2)).get());
    }
    @Test void creaElPedidoConElUsuarioAutenticadoYPermiteCobrar() {
        var u = new Usuario(); u.setUsername("mozo"); u.setRol(Rol.MOZO); when(usuarios.porUsername("mozo")).thenReturn(u);
        req.addParameter("usuario", "administrador"); req.addParameter("tipo", "AQUI"); req.addParameter("producto", "1");
        req.addParameter("cantidad", "1"); req.addParameter("metodo", "EFECTIVO"); req.addParameter("recibido", "20");
        when(caja.crearPedido(any(), eq(u), eq(MetodoPago.EFECTIVO), any(), any())).thenReturn(new CajaService.Resultado(pedido, new BigDecimal("5.00"), true));
        assertEquals(200, controlador.crear(req, auth).getStatusCode().value());
        verify(caja).crearPedido(any(), eq(u), eq(MetodoPago.EFECTIVO), eq(new BigDecimal("20")), isNull());
    }
    @Test void elDetalleAjenoRespondeComoPedidoInexistente() {
        when(pedidos.propio(5, "mozo")).thenThrow(new IllegalArgumentException("El pedido no existe."));
        assertThrows(ResponseStatusException.class, () -> controlador.detalle(5, new ExtendedModelMap(), auth));
        verifyNoInteractions(historial, caja);
    }
    @Test void elCobroUsaLaComprobacionDePropiedad() {
        req.setRequestURI("/mozo/pedido/7/cobrar"); req.addParameter("metodo", "YAPE");
        when(caja.cobrarPropio(eq(7), eq("mozo"), eq(MetodoPago.YAPE), isNull(), isNull(), isNull(), any())).thenReturn(new CajaService.Resultado(pedido, BigDecimal.ZERO, true));
        when(caja.saldo(pedido)).thenReturn(BigDecimal.ZERO);
        assertEquals(200, controlador.cobrar(7, req, auth).getStatusCode().value());
        verify(caja).cobrarPropio(eq(7), eq("mozo"), eq(MetodoPago.YAPE), isNull(), isNull(), isNull(), any());
        verify(caja, never()).cobrar(any(), any(), any(), any());
    }
}
