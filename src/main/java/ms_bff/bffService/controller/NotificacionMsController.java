package ms_bff.bffService.controller;

import ms_bff.bffService.proxy.MicroserviceProxy;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Redirige al MS-Notificacion (puerto 8085) la bandeja de notificaciones.
 *
 * Rutas que maneja (todas protegidas — requieren JWT):
 *  /notificaciones/** → bandeja, marcar leida, contador de no leidas, evento interno
 *
 * El JWT filter ya validó el token antes de llegar aquí.
 * MS-Notificacion no tiene seguridad propia, así que el BFF es la única barrera.
 */
@RestController
@RequiredArgsConstructor
public class NotificacionMsController {

    private final MicroserviceProxy proxy;

    @Value("${ms-notificacion.url}")
    private String msNotificacionUrl;

    @RequestMapping({
        "/notificaciones/**"
    })
    public ResponseEntity<String> proxyToNotificacionMs(HttpServletRequest request) {
        return proxy.forward(request, msNotificacionUrl, request.getRequestURI());
    }
}
