package ms_bff.bffService.controller;

import ms_bff.bffService.proxy.MicroserviceProxy;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Redirige al MS-Mensajeria (puerto 8086) el chat interno docente-apoderado.
 *
 * Rutas que maneja (todas protegidas — requieren JWT):
 *  /mensajes/** → enviar, conversación, bandeja de entrada/enviados, marcar leído
 *
 * El JWT filter ya validó el token antes de llegar aquí.
 * MS-Mensajeria no tiene seguridad propia, así que el BFF es la única barrera.
 */
@RestController
@RequiredArgsConstructor
public class MensajeriaMsController {

    private final MicroserviceProxy proxy;

    @Value("${ms-mensajeria.url}")
    private String msMensajeriaUrl;

    @RequestMapping({
        "/mensajes/**"
    })
    public ResponseEntity<String> proxyToMensajeriaMs(HttpServletRequest request) {
        return proxy.forward(request, msMensajeriaUrl, request.getRequestURI());
    }
}
