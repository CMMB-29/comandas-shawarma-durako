# Shawarma Durako · Comandas digitales

<p align="center"><img src="docs/portada.jpg" alt="Punto de venta para Shawarma Durako" width="100%"></p>

<p align="center">
<img src="https://img.shields.io/badge/Java-21-orange?logo=openjdk" alt="Java 21">
<img src="https://img.shields.io/badge/Spring_Boot-4-6DB33F?logo=springboot&logoColor=white" alt="Spring Boot 4">
<img src="https://img.shields.io/badge/MySQL-8-4479A1?logo=mysql&logoColor=white" alt="MySQL 8">
<img src="https://img.shields.io/badge/WebSocket-tiempo_real-blue" alt="WebSocket">
<img src="https://img.shields.io/badge/Docker-listo-2496ED?logo=docker&logoColor=white" alt="Docker">
<img src="https://img.shields.io/badge/pruebas-74-brightgreen" alt="74 pruebas">
</p>

> Proyecto real en producción, desarrollado por **Carlos Mosquera** ([Al Toque Sistemas](https://www.instagram.com/altoquesistemas/)) para un local de shawarmas en Lima.
> Este repositorio es una copia pública del código, sin datos reales del negocio.


Sistema de pedidos, cocina en vivo (KDS) y caja para **Shawarma Durako**.
Java 21, Spring Boot 4, MySQL 8, Thymeleaf y WebSocket.

## Pantallas

<p align="center"><img src="docs/pantallas.jpg" alt="Pantallas del sistema en el celular" width="100%"></p>

## Qué hace

| Pantalla | Quién la usa | Para qué |
|---|---|---|
| **Nuevo pedido** (`/caja`, `/mozo`) | Caja, Mozo, Admin | Arma el pedido (quitar ingredientes, cremas, adicionales, nota), comer aquí / para llevar / delivery, descuento o cortesía, y cobra: efectivo con vuelto, Yape, Plin o tarjeta con su número de operación, o "después". Con el teléfono del delivery recuerda al cliente frecuente. |
| **Pedidos** (`/caja/pedidos`) | Caja, Admin | Pedidos de hoy en vivo y los **abiertos de días anteriores**. Cobrar, entregar, delivery "en camino" con su repartidor, anular. |
| **Detalle del pedido** | Caja, Mozo, Admin | Pagos (quién cobró, operación, vuelto), descuentos, correcciones, devoluciones e historial completo. |
| **Cocina** (`/cocina`) | Cocina, Admin | Comandas en vivo con campana, colores por demora, "por hacer" agrupado por producto, pantalla siempre encendida. |
| **Cierre** (`/caja/cierre`) | Caja, Admin | Apertura con fondo inicial, gastos, **conteo del efectivo con diferencia** (sobra/falta), rendición por persona y **ticket del cierre** (lo único que se imprime). |
| **Inicio** (`/admin/dashboard`) | Admin | Lo vendido hoy y el **control del día**: anulaciones, descuentos y devoluciones con quién las hizo. |
| **Ventas** (`/admin/ventas`) | Admin | Reporte por rango, horas pico, quién vendió, **tiempo de cocina por shawarma**, control y Excel. |
| **Carta**, **Usuarios**, **Ajustes** | Admin | Productos y existencias; cuentas (crear, editar nombre y rol, clave, desactivar); datos del negocio, PIN de supervisor y respaldos. |
| **Mi cuenta** (`/cuenta`) | Todos | Cambiar la propia contraseña y el tema claro/nocturno. |

### Control del dinero

- **PIN de supervisor** (Admin > Ajustes): la caja lo necesita para anular un pedido ya cobrado o hacer un descuento o corrección
  que obliga a devolver dinero. Sin PIN configurado, solo el administrador puede hacerlo. Cada uso queda en el historial.
- Cada pago guarda **quién cobró**: el cierre muestra cuánto efectivo debe entregar cada persona.
- El **cierre** compara lo que debería haber (fondo + efectivo − gastos) con lo que se contó. Si sobra o falta, pide una observación.
- Los mozos no pueden aplicar descuentos.
- Desactivar a alguien, cambiarle la contraseña o el rol **cierra sus sesiones abiertas** al instante.

> Solo se imprime el **ticket del cierre de caja**; los pedidos no imprimen ticket. Nada de esto es comprobante electrónico SUNAT. Para boletas y facturas electrónicas
> hace falta contratar un proveedor autorizado (OSE/PSE) e integrarlo.

> **Propuesta pendiente de aprobación:** la carta web para clientes (QR y pedidos por WhatsApp) está lista en la rama
> `propuesta-carta-web`. Para activarla, se integra esa rama en `master`.

## Cómo correrlo en tu computadora

Necesitas **Java 21** y **MySQL 8**.

```powershell
# Windows (PowerShell)
$env:DB_PASSWORD="tu-clave-de-mysql"
$env:ADMIN_PASSWORD="una-clave-segura-de-8-o-mas"
$env:SPRING_PROFILES_ACTIVE="dev"
.\mvnw.cmd spring-boot:run
```

```bash
# Linux / Mac
export DB_PASSWORD="tu-clave-de-mysql" ADMIN_PASSWORD="una-clave-segura-de-8-o-mas" SPRING_PROFILES_ACTIVE=dev
./mvnw spring-boot:run
```

Abre <http://localhost:8080> y entra con `admin` y la contraseña de `ADMIN_PASSWORD` (si no la definiste, el sistema
inventa una y la muestra **una sola vez** en la consola). Luego:

1. **Usuarios**: crea las cuentas de caja, mozo y cocina.
2. **Ajustes**: define el **PIN de supervisor**, la dirección y los montos rápidos de delivery.
3. **Carta > Bebidas**: ponle precio y existencias al **Maracuyá** (empieza agotado).

| Variable | Para qué | Por defecto |
|---|---|---|
| `DB_URL` | Conexión a MySQL (la base se crea sola) | `jdbc:mysql://localhost:3306/bd_durako?...` |
| `DB_USER` / `DB_PASSWORD` | Usuario y clave de MySQL | `root` / `mysql` |
| `ADMIN_USER` / `ADMIN_PASSWORD` | Admin que se crea la primera vez | `admin` / una al azar |
| `RESPALDO_CARPETA` | Dónde se guardan los respaldos | `~/durako-respaldos` |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | Servidor de correo para enviar el respaldo de cada noche | (sin correo) |
| `SPRING_PROFILES_ACTIVE` | `dev` para ver cambios de plantillas sin reiniciar | (ninguno) |

Para Gmail: `SPRING_MAIL_HOST=smtp.gmail.com`, `SPRING_MAIL_PORT=587`, tu correo en `SPRING_MAIL_USERNAME`, una
[contraseña de aplicación](https://myaccount.google.com/apppasswords) en `SPRING_MAIL_PASSWORD`, y además
`SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH=true` y `SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE=true`.
Luego escribe en **Ajustes > Respaldos** el correo que recibirá las copias.

## Publicarlo (Render u otro servidor con Docker)

El `Dockerfile` ya está listo. Define `DB_URL`, `DB_USER`, `DB_PASSWORD` y `ADMIN_PASSWORD` apuntando a un MySQL en la nube.
Opcional: un monitor externo que visite `/salud` para que el servidor gratuito no se duerma.

> Si tu servidor no tiene disco persistente, los respaldos guardados ahí se borran al reiniciar.
> Configura el correo de respaldos o descarga uno cada semana desde **Ajustes** y guárdalo en Drive.
> Con **Verificar** puedes comprobar que un respaldo está completo antes de necesitarlo.

## Seguridad

- No hay contraseñas en el código: todo va por variables de entorno.
- `respaldos/`, `*.sql` y `.env` están en `.gitignore`: los datos del negocio nunca se suben al repositorio.
- 5 intentos fallidos de contraseña (o de PIN) bloquean 5 minutos.
- Los precios y descuentos siempre se calculan en el servidor con la carta; la pantalla no los puede alterar.
- Los cobros y pedidos se pueden reintentar sin duplicarse (clave de operación).

## Pruebas

```bash
./mvnw test                                  # 74 pruebas, sin base de datos
node --test src/test/js/operaciones.test.cjs # reintentos de app.js
```

## Cambios en la base de datos

Las tablas las crea **Flyway** con `src/main/resources/db/migration/V1__...sql` a `V10__...sql`.
No edites esos archivos: cualquier cambio va en uno nuevo (`V11__...sql`).
