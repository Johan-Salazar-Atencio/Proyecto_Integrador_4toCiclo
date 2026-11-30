package com.plantia.config;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.plantia.models.Usuario;
import com.plantia.repositories.UsuarioRepository;
import com.plantia.util.TokenSesion;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Cierra la suplantacion por header X-User-Id: toda peticion a /api/v1/*
 * (excepto /api/v1/auth/*) debe incluir un X-Session-Token valido para el
 * usuario indicado. Sin token, con token que no coincide o con la sesion
 * caducada -> 401. En la BD solo esta el hash del token (TokenSesion).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuthFilter extends OncePerRequestFilter {

    private final UsuarioRepository usuarioRepo;
    private final ObjectMapper mapper = new ObjectMapper();

    public AuthFilter(UsuarioRepository usuarioRepo) {
        this.usuarioRepo = usuarioRepo;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // getRequestURI() es la ruta cruda: "/api;x=1/v1/plantas" o "/api/v1;x=1/plantas" no empiezan por
        // "/api/v1/" pero Spring las enruta igual (quita los ";parametros"), y se saltaban este filtro.
        // Ninguna ruta del API usa ";": se rechaza. Y se decide con la ruta ya normalizada por el servidor.
        String crudo = request.getRequestURI();
        if (crudo.contains(";") || crudo.toLowerCase().contains("%3b")) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            response.setContentType("application/json;charset=UTF-8");
            mapper.writeValue(response.getWriter(), java.util.Map.of("error", "Ruta inválida"));
            return;
        }
        String path = rutaNormalizada(request);
        if (!requiereSesion(path)) {
            chain.doFilter(request, response);
            return;
        }

        String userIdHeader = request.getHeader("X-User-Id");
        String token = request.getHeader("X-Session-Token");
        int userId;
        try {
            userId = Integer.parseInt(userIdHeader == null ? "" : userIdHeader.trim());
        } catch (NumberFormatException e) {
            rechazar(response, "Falta o es inválido X-User-Id");
            return;
        }

        Optional<Usuario> opt = usuarioRepo.findById(userId);
        if (opt.isEmpty()) {
            rechazar(response, "Usuario no encontrado");
            return;
        }
        Usuario u = opt.get();
        boolean caducada = u.getSessionExpira() == null || u.getSessionExpira().isBefore(LocalDateTime.now());
        if (caducada || !TokenSesion.coincide(u.getSessionToken(), token)) {
            rechazar(response, "Sesión inválida o expirada. Inicia sesión de nuevo.");
            return;
        }

        chain.doFilter(request, response);
    }

    /** Ruta decodificada y normalizada por el contenedor (sin "..", "//" ni ";parametros"). */
    static String rutaNormalizada(HttpServletRequest request) {
        String servlet = request.getServletPath() == null ? "" : request.getServletPath();
        String info = request.getPathInfo() == null ? "" : request.getPathInfo();
        String ruta = servlet + info;
        return ruta.isEmpty() ? request.getRequestURI() : ruta;
    }

    /** Todo /api/v1/... pide sesión, salvo login y registro. */
    static boolean requiereSesion(String path) {
        String p = path.replaceAll("/{2,}", "/");
        return (p.equals("/api/v1") || p.startsWith("/api/v1/")) && !p.startsWith("/api/v1/auth/");
    }

    private void rechazar(HttpServletResponse response, String mensaje) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType("application/json;charset=UTF-8");
        mapper.writeValue(response.getWriter(), java.util.Map.of("error", mensaje));
    }
}
