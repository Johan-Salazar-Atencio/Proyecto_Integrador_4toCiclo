package com.plantia.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** Rutas que antes se saltaban la comprobación de sesión. */
class AuthFilterTest {

    private final AuthFilter filtro = new AuthFilter(null);

    private MockHttpServletResponse pasar(String uriCruda) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", uriCruda);
        req.addHeader("X-User-Id", "3");
        MockHttpServletResponse res = new MockHttpServletResponse();
        filtro.doFilter(req, res, new MockFilterChain());
        return res;
    }

    @Test
    void rechaza_parametros_de_ruta_con_punto_y_coma() throws Exception {
        assertEquals(400, pasar("/api/v1;x=1/usuarios/me").getStatus());
        assertEquals(400, pasar("/api;x/v1/plantas").getStatus());
        assertEquals(400, pasar("/api/v1/plantas%3B").getStatus());
    }

    @Test
    void decide_con_la_ruta_normalizada() {
        assertTrue(AuthFilter.requiereSesion("/api/v1/plantas"));
        assertTrue(AuthFilter.requiereSesion("/api//v1/plantas"));
        assertTrue(AuthFilter.requiereSesion("/api/v1"));
        assertFalse(AuthFilter.requiereSesion("/api/v1/auth/login"));
        assertFalse(AuthFilter.requiereSesion("/api/health"));
        assertFalse(AuthFilter.requiereSesion("/files/foto.jpg"));
    }
}
