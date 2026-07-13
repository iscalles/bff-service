# BFF Service — Colegio Bernardo O'Higgins

Backend For Frontend del sistema **Libro de Clases Digital** (DSY1106 Fullstack III).  
Actúa como punto de entrada único para el cliente Angular: valida el JWT, inyecta la identidad del usuario y reenvía cada petición al microservicio correspondiente.

---

## Arquitectura

```
Angular (4200)
      │  Authorization: Bearer <JWT>
      ▼
┌─────────────────────────────────┐
│           BFF (8080)            │
│  JwtAuthenticationFilter        │  ← valida token, puebla SecurityContext
│  SecurityConfig (CORS / rutas)  │  ← protege rutas, permite login/refresh
│  MicroserviceProxy              │  ← reenvía request + inyecta X-User-Id
└────────────┬────────────────────┘
             │ RestTemplate
    ┌────────┬┴──────┬───────────┬────────────┐
    ▼        ▼       ▼           ▼            ▼
ms-auth  ms-usuario ms-academico ms-asistencia ms-notificacion  ms-mensajeria
 (8082)   (8081)      (8083)       (8084)        (8085)           (8086)
```

El BFF no tiene base de datos ni lógica de negocio propia. Su única responsabilidad es ser un **proxy inteligente y seguro**.

---

## Módulos internos

| Clase | Responsabilidad |
|---|---|
| `JwtAuthenticationFilter` | Extrae el Bearer token, valida con `JwtService`, registra la autenticación en `SecurityContextHolder` |
| `JwtService` | Valida firma/expiración, extrae `subject` (idUsuario) y claim `roles` |
| `SecurityConfig` | Define rutas públicas y CORS para `localhost:4200` |
| `MicroserviceProxy` | Copia headers, inyecta `X-User-Id`, llama al MS con `RestTemplate`, maneja errores 4xx/5xx/conexión |
| Controllers (×6) | Delegan a `MicroserviceProxy` apuntando a la URL del MS correspondiente |

---

## Rutas y microservicio destino

| Prefijo | Microservicio | Puerto |
|---|---|---|
| `/auth/**`, `/cuenta-acceso/**`, `/refresh-token/**` | ms-auth | 8082 |
| `/usuario/**`, `/usuario-rol/**`, `/estudiante/**`, `/docente/**`, `/apoderado/**`, `/apoderado-estudiante/**` | ms-usuario | 8081 |
| `/cursos/**`, `/asignaturas/**`, `/evaluaciones/**`, `/matriculas/**`, `/calificaciones/**`, `/horario-clase/**`, `/curso-asignatura/**` | ms-academico | 8083 |
| `/asistencia/**`, `/conducta/**`, `/fecha-excluida/**`, `/periodo-escolar/**` | ms-asistencia | 8084 |
| `/notificacion/**`, `/historial-notificacion/**` | ms-notificacion | 8085 |
| `/mensaje/**` | ms-mensajeria | 8086 |

### Rutas públicas (no requieren JWT)

```
POST /auth/login
POST /auth/refresh
POST /auth/recuperar-password
```

Todas las demás rutas requieren `Authorization: Bearer <token>` válido.

---

## Flujo de una petición autenticada

```
1. Angular envía:  GET /cursos  +  Authorization: Bearer eyJ...
2. JwtAuthenticationFilter extrae el token
3. JwtService valida firma y expiración
4. Si válido → idUsuario="42", roles=["DOCENTE"] → SecurityContextHolder
5. SecurityConfig permite el acceso (ruta protegida + usuario autenticado)
6. AcademicoMsController llama a MicroserviceProxy.forward()
7. MicroserviceProxy:
   a. Copia headers originales (excepto Host y Content-Length)
   b. Inyecta X-User-Id: 42
   c. Llama RestTemplate → http://localhost:8083/cursos
8. Retorna la respuesta del MS al Angular conservando status y Content-Type
```

### Header `X-User-Id`

El BFF inyecta este header en cada request downstream. Los microservicios lo usan para saber qué usuario está operando sin necesidad de validar el JWT ellos mismos.

---

## Configuración

```properties
# application.properties
server.port=8080

ms-auth.url=http://localhost:8082
ms-usuario.url=http://localhost:8081
ms-academico.url=http://localhost:8083
ms-asistencia.url=http://localhost:8084
ms-notificacion.url=http://localhost:8085
ms-mensajeria.url=http://localhost:8086

# Debe ser el mismo secret que usa ms-auth para firmar los tokens
jwt.secret=<mismo-secret-que-ms-auth>
```

> **Importante:** `jwt.secret` debe coincidir exactamente con el configurado en `ms-auth`. Si difieren, todos los tokens serán rechazados como inválidos.

---

## Instalación y ejecución

```bash
# Desde la carpeta bffService/
./mvnw clean package -DskipTests
./mvnw spring-boot:run
```

El servidor arranca en `http://localhost:8080`.

### Verificación rápida

```bash
# Login (ruta pública — sin token)
curl -X POST http://localhost:8080/auth/login \
  -H "Content-Type: application/json" \
  -d '{"rutUsuario":"11.111.111-1","password":"admin123"}'

# Ruta protegida sin token → 401
curl http://localhost:8080/cursos
```

---

## Tests unitarios

```bash
./mvnw test -Dtest="JwtServiceTest,MicroserviceProxyTest" -Dsurefire.failIfNoSpecifiedTests=false
```

| Clase de test | Tests | Casos cubiertos |
|---|---|---|
| `JwtServiceTest` | 10 | Token válido, expirado, malformado, vacío, firmado con otro secret; extracción de `idUsuario` y `roles` con/sin claim |
| `MicroserviceProxyTest` | 10 | Respuesta 200, query string con y sin parámetros, error 404/500/503, inyección de `X-User-Id`, exclusión de headers `Host`/`Content-Length`, body POST |

Los tests usan `@ExtendWith(MockitoExtension.class)` y `MockHttpServletRequest` — no requieren base de datos ni Spring context.

---

## Patrón BFF: por qué existe

| Problema | Solución en el BFF |
|---|---|
| CORS: Angular no puede llamar directo a 6 puertos distintos | Un solo origen `localhost:8080` con CORS habilitado |
| Seguridad duplicada: cada MS tendría que validar JWT | JWT se valida una sola vez en el BFF; los MS confían en `X-User-Id` |
| Acoplamiento frontend-backend: Angular conocería puertos internos | El frontend solo conoce el BFF; la arquitectura interna es transparente |

---

## Stack tecnológico

| Tecnología | Versión | Uso |
|---|---|---|
| Java | 21 | Lenguaje |
| Spring Boot | 3.2.12 | Framework base |
| Spring Security | 6.x | Protección de rutas y filtro JWT |
| JJWT (jjwt-api) | 0.12.6 | Validación de tokens JWT |
| Lombok | latest | Reducción de boilerplate |
| JUnit 5 + Mockito | (via spring-boot-starter-test) | Tests unitarios |
| Spring Security Test | (via spring-security-test) | `MockHttpServletRequest` en tests |
