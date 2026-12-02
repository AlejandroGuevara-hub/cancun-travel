# CancunTravel

MVP acad?mico para una agencia de viajes, con Java 25, Spring Boot, Thymeleaf y PostgreSQL. Las reservas son de prueba y no realizan pagos.

## Configuraci?n en Windows

1. Inicie PostgreSQL y cree una base vac?a llamada `cancuntravel`. Por ejemplo, conectado con una cuenta que tenga permiso `CREATEDB`, ejecute `CREATE DATABASE cancuntravel;` en psql o pgAdmin.
2. En PowerShell, desde la raíz del proyecto, configure las variables para la sesi?n actual con sus credenciales reales de PostgreSQL:

```powershell
$env:DB_URL = 'jdbc:postgresql://localhost:5432/cancuntravel'
$env:DB_USERNAME = 'su_usuario'
$env:DB_PASSWORD = 'su_contrase?a'
powershell -ExecutionPolicy Bypass -File .\iniciar-dev.ps1
```

El script activa `dev` para ese proceso y ejecuta Maven. Tambi?n puede activar `$env:SPRING_PROFILES_ACTIVE = 'dev'` y ejecutar `.\mvnw.cmd spring-boot:run`. Abra http://localhost:8080/welcome. Hibernate crea o actualiza las tablas. La aplicaci?n no crea la base de datos PostgreSQL ni migra datos anteriores de H2 autom?ticamente.

El perfil `dev` crea las siguientes cuentas si no existen. Todas usan **Cancun2026!**. Tambi?n crea tres viajes y ejemplos de presupuesto y evento cuando las tablas correspondientes están vac?as. Los datos existentes no se restablecen al reiniciar. Use una base separada y no active `dev` en producci?n.

| Usuario | Rol |
| --- | --- |
| administrador | ADMINISTRADOR |
| dueno | DUENO |
| empleado | EMPLEADO |
| guia | GUIA |
| usuario | USUARIO |

## Recorrido de demostración

1. Visite la bienvenida y el cat?logo; abra un viaje.
2. Inicie sesi?n como `usuario`, registre una reserva de prueba y consulte Mis reservas.
3. Con `administrador` cree o edite un viaje y gestione una cuenta. `dueno` tambi?n puede crear o editar viajes.
4. Con `empleado` registre un presupuesto; con `administrador` pres?ntelo al due?o y luego, con `dueno`, apru?belo o rech?celo.
5. Con `guia` registre una salida o actividad. Cierre sesi?n entre roles.

## Pruebas y limitaciones

Ejecute `.\mvnw.cmd test`; las pruebas usan H2 en memoria. La desactivaci?n impide nuevos inicios de sesi?n, pero no cierra sesiones ya abiertas. Los eventos forman una bitácora compartida y pueden asociarse a los viajes asignados al guía para registrar su finalización. Las reservas son de un cupo y no incluyen pago, cancelaci?n ni confirmaci?n externa. No hay recuperaci?n de contrase?a, edici?n de roles, migraciones controladas ni aprovisionamiento de administrador para producci?n. Los estilos y la ilustraci?n funcionan sin conexi?n; Bootstrap y las fuentes se cargan desde CDN cuando están disponibles.

## Sprint 2

El empleado puede asignar un gu?a activo y registrar notas desde el detalle de un viaje. Los presupuestos pasan del empleado al administrador y, tras su presentaci?n, al due?o para su aprobaci?n o rechazo. El administrador tambi?n puede registrar presupuestos. El cat?logo permite buscar viajes.

Antes de abrir una base PostgreSQL de una versi?n anterior, realice una copia de seguridad. Al arrancar, el script de inicializaci?n actualiza los presupuestos pendientes y a?ade la versi?n de viaje necesaria para evitar sobrescrituras; requiere permisos ALTER y UPDATE. Consulte [SPRINT2.md](SPRINT2.md).

## Estructura del proyecto

El código Java está bajo `src/main/java/com/cancuntravel/app`:

- `config`: seguridad y datos de demostración.
- `controller`: solicitudes y navegación web.
- `domain`: entidades JPA y enumeraciones del negocio.
- `repository`: acceso a datos con Spring Data JPA.
- `service`: operaciones y transacciones de negocio.
- `web/form`: objetos para validar formularios.

La clase principal permanece en el paquete raíz para que Spring detecte los componentes. Las vistas Thymeleaf están en `src/main/resources/templates`, los archivos estáticos en `src/main/resources/static` y las pruebas en `src/test/java`, con paquetes correspondientes.
