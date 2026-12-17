# Plan de Leviatan v3

App Android personal de buses de Vigo. Todo gratis, sin anuncios y sin servidor propio. Nombre, logo y diseño propios: las capturas de otras apps solo sirven de referencia de funciones.

✅ = ya hecho en la versión 0.1.0

## Estructura de la app

Barra inferior con 5 pestañas y Ajustes en un engranaje arriba a la derecha.

| Pestaña | Qué lleva |
|---|---|
| **Ir a** (inicio) | Saludo y fecha · buscador "¿A dónde vas?" · atajos *Desde tu ubicación*, *Salir ahora*, *Casa*, *Trabajo* · banner de avisos · **Tus paradas** (favoritas con minutos en directo) · **Mis trayectos** · **A tu lado** (parada más cercana). Lo que aún no funcione se oculta hasta su fase: nada de botones muertos. |
| **Mapa** | Todas las paradas · indicador *En directo* / *Sin conexión (horario)* · tarjeta flotante **Lo más cercano** (metros, minutos a pie y próximos buses) · mi ubicación · recorridos y buses (fase 2) |
| **Paradas** | Buscador "Calle, parada o número" con **Recientes** · **Paradas cerca de ti** en tarjetas con número y líneas · botón **Escanear QR** |
| **Líneas** | Buscador por número o nombre · lista con chapa de color y **sentido / cabecera** · entrada **Interurbanos** (Cangas, Moaña, Redondela, Baiona…) |
| **Widgets** | Vista previa de cada widget, cada cuánto se refresca y botón **Añadir a la pantalla de inicio** |
| **Ajustes** (engranaje) | Tema (Vaporwave, Pinheiro, Azules, Rojos, Blanco, Negro) y modo claro / oscuro / automático · fecha de los horarios y **Actualizar ahora** · **Exportar / importar copia de seguridad (JSON)** · permisos y batería |

## Logo y temas ✅

- **Logo:** el yin-yang de dragones en rosa y morado (icono de la app y pantalla de carga).
- **Temas** en Ajustes, cada uno con variante clara y oscura (modo Automático, Claro u Oscuro):

| Tema | Colores |
|---|---|
| **Vaporwave** (por defecto) | #3A0CA3 · #7209B7 · #F72585 · #FFB3D1 |
| **Pinheiro** | #0B2A24 · #15574A · #2E9E7E · #B7E7CE |
| **Azules** | #ABD2FA · #7692FF · #1B2CC1 · #3D518C · #091540 |
| **Rojos** | #FFF9F2 · #FFCAD0 · #F10222 · #892325 · #250202 |
| **Blanco** | blanco y negro, siempre claro |
| **Negro** | negro puro, siempre oscuro (ahorra batería en pantallas OLED) |

Los widgets de la fase 4 seguirán el tema elegido.

## Fases

### Fase 1 · Base ✅
- ✅ Pantalla de parada: cuenta atrás gigante, barra del bus acercándose, demás buses y horario programado
- ✅ Directo cada 20 s; horarios GTFS descargados y guardados en el móvil
- ✅ Si el directo falla: aviso, último dato con "hace X s" y horario programado debajo
- ✅ Mapa con paradas, cercanas, buscador con recientes, favoritas
- ✅ Temas Vaporwave, Pinheiro, Azules, Rojos, Blanco y Negro, con modo claro / oscuro / automático, y logo de dragones
- ✅ Ajustes con fecha de los horarios y "Actualizar ahora"; renovación automática (con datos móviles solo si caducan)

### Fase 1b · Nueva estructura y horarios completos ✅
- ✅ Pestañas **Ir a**, **Mapa**, **Paradas** y **Líneas**, con Ajustes en el engranaje (la pestaña Widgets llega con los widgets, en la fase 4)
- ✅ **Ir a**: saludo y fecha, atajos *Cerca de ti*, *Casa* y *Trabajo* (cada uno apunta a una parada), **Tus paradas** con minutos en directo y **A tu lado**. El buscador de destino y *Mis trayectos* aparecen en la fase 3
- ✅ **Mapa** con *En directo*, tarjeta **Lo más cercano** (metros, minutos a pie y próximos buses)
- ✅ **Paradas**: buscador, recientes y cercanas en tarjetas
- ✅ **Líneas**: buscador, colores, destinos de cada sentido y detalle de línea con paradas en orden, cambio de sentido y **horario completo por parada y día**
- ✅ **Horario completo del día** en cada parada, por línea y destino (hoy, mañana…)
- ✅ Directo guardado: al volver a una parada se ve el último dato al instante, con "En directo" o "Último directo hace X"
- ✅ **Ajustes** por secciones: tema, apariencia, estilo de parada (*Completo* o *Minimalista*), margen del aviso de tu bus, Casa y Trabajo, ubicación, horarios cargados, fuentes de datos
- ✅ **Copia de seguridad (JSON):** exportar e importar favoritas, Casa, Trabajo y tema

### Fase 2 · Líneas y buses en el mapa ✅
- ✅ Recorridos reales de cada línea (trazados del GTFS) guardados en el móvil
- ✅ Detalle de línea con pestaña **Mapa**: recorrido, paradas y buses moviéndose (posición estimada con los metros del directo, cada 30 s)
- ✅ Selector rápido de sentido, mostrando siempre el destino final
- ✅ En cada parada, **mapa de los buses que se acercan** con el tramo que les queda
- ✅ Tocar una parada en el mapa: líneas que pasan (tocas una y abre la línea), próximos buses y botón para abrirla
- ✅ Paradas del mapa con el **loro** del logo, del color del tema elegido
- ✅ **Casa y Trabajo son direcciones reales** (calle y número, o tu ubicación actual), con sus paradas más cercanas y el directo

### Fase 3 · Rutas tipo Moovit con direcciones reales
- **Buscador ¿A dónde vas?** con direcciones, calles y sitios reales (no de parada a parada): origen y destino pueden ser cualquier punto, tu ubicación, Casa o Trabajo
- **Motor de rutas en el móvil** (tipo RAPTOR) sobre los horarios GTFS: andar hasta la parada, bus, transbordos y andar hasta el destino
- **Tramos a pie por calles reales** (OSRM de FOSSGIS, perfil a pie) en vez de en línea recta
- Rutas con transbordos: hora de salida y llegada, número de cada bus, dónde subir y bajar, paradas y minutos a pie; corregidas con el directo
- *Salir ahora / Salir a las / Llegar antes de*, *Andar menos* / *menos transbordos*, comparar rutas en el mapa
- **Mis trayectos:** guardar una ruta y verla en Ir a con el siguiente bus

### Fase 4 · Viaje en curso, avisos y widgets
- Botón **Voy a hacerla** que activa **Tu viaje**: "Bájate en X", hora de llegada, paradas que faltan y barra origen → destino
- **Navegación como Google Maps:** el mapa sigue tu posición con la ruta dibujada, indicaciones paso a paso a pie ("gira a la derecha en Rúa X", "tu parada está a 50 m"), y dentro del bus las paradas que faltan; se recalcula si te desvías
- Servicio en primer plano para que Android no corte **Tu viaje**, con permisos pedidos solo cuando hacen falta (notificaciones y exclusión de ahorro de batería)
- Viaje en la pantalla de bloqueo y aviso "bájate en la próxima"
- Avisos "sal ya", "tu bus está a 5 min" y transbordo justo con plan B
- Widgets **Parada**, **Tu viaje**, **Paradas cercanas** y **Trayecto habitual**, con botón de refrescar en el propio widget y actualización automática espaciada para no gastar batería
- **Accesos directos:** mantener pulsado el icono para abrir Casa, Trabajo o la parada más cercana
- Pestaña **Widgets** con vista previa y "Añadir a la pantalla de inicio"

### Fase 5 · Extras
- **Escanear QR** de la parada
- **Avisos de transporte** (desvíos y obras) con banner en Ir a; falta confirmar la fuente
- **Interurbanos** de la Xunta (Cangas, Moaña, Redondela, Baiona…), solo horarios
- Rutas que tienen en cuenta la lluvia, compartir llegada por WhatsApp y Street View de la parada
- **Idioma:** Galego, Castellano o Como el móvil

## Fuera por ahora
- Búsqueda con IA
- Ubicación compartida en vivo (necesita servidor)
- Pago de billetes
- **Evitar cuestas:** necesita datos de altitud de todo Vigo en el móvil o un servicio externo; se puede retomar después de la fase 3

## Qué cambió respecto al v2
- **Room → SQLite directo:** la app ya usa SQLite; pasar a Room obliga a reescribir la capa de datos sin ganar nada.
- **Sin Nominatim:** sus normas no permiten usarlo para buscar mientras escribes. Photon sí, y usa los mismos datos.
- **Sin lógica propia de festivos:** el GTFS del Concello ya trae los días especiales de Vigo y Galicia; duplicarlo podría contradecirlo.
- **Sin ubicación en segundo plano:** el servicio en primer plano de Tu viaje ya permite seguirte; ese permiso extra es el más intrusivo de Android.
- **Evitar cuestas a "Fuera por ahora":** ver arriba.
- **Recientes, horario de respaldo y "Actualizar ahora"** pasan a la fase 1 porque ya están hechos.
