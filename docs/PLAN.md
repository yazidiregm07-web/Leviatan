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
- ✅ Paradas del mapa con el **chocobo** del logo, del color del tema elegido
- ✅ **Casa y Trabajo son direcciones reales** (calle y número, o tu ubicación actual), con sus paradas más cercanas y el directo

### Fase 3 · Rutas tipo Moovit con direcciones reales ✅ (v0.5.0)
- ✅ **Buscador ¿A dónde vas?** a pantalla completa con direcciones reales: números de portal oficiales de CartoCiudad (IGN) + calles y sitios de OpenStreetMap, priorizando Vigo; también paradas, Tu ubicación, Casa, Trabajo y recientes (con Borrar y ✕)
- ✅ **Motor de rutas en el móvil** (RAPTOR) sobre los horarios GTFS: andar hasta la parada, bus, hasta 2 transbordos y andar hasta el destino (~15 ms por búsqueda)
- ✅ *Salir ahora / Salir a las / Llegar antes de* con días (los que publica Vitrasa) y hora ±15; ordenar por *Mejores*, *Menos transbordos*, *Andar menos*
- ✅ Detalle de la ruta en el mapa (bus con su color, tramos a pie punteados), paradas intermedias y minutos en directo del primer bus
- ✅ **Mis trayectos:** guardar una ruta y abrirla desde Ir a
- ✅ Primer paso de la guía: botón **Empezar** que sigue tu posición y dice qué toca (camina hasta X, espera el 10, quedan 3 paradas, bájate en la próxima) mientras la pantalla está abierta
- ✅ Mapa pintado con los colores del tema (opción «Clásico» en Ajustes)
- ✅ (v0.6.0) Tramos a pie por calles reales (OSRM de OpenStreetMap) con indicaciones (sin Google: todo OpenStreetMap + MapLibre)
- ✅ (v0.7.0) Tiempos a pie de cada ruta con la distancia real por calles (avisa si un trasbordo queda justo) y guía midiendo a lo largo de la calle
- ✅ (v0.6.0) Si Vitrasa publica el horario sin el día de hoy, se usa el de un día equivalente (con aviso)
- ✅ (v0.6.0) En la parada, tocar un bus abre por dónde viene (mapa), cuándo llega y su recorrido desde tu parada

### v0.8.0 · Arreglos para la prueba en la calle (18/12) ✅
- ✅ Inicio: una sola fila de atajos (Desde, Salir, Casa, Trabajo, Paradas cerca), sin duplicados
- ✅ Mapa de la ruta y de la guía: botones para agrandarlo o achicarlo (4 tamaños, hasta pantalla completa) y para acercar o alejar
- ✅ Chocobos más pequeños y a un lado de la línea, con la pata en la parada (punto exacto marcado), solo en el mapa de la ruta y la guía
- ✅ Aviso cuando el bus en directo llega antes de que te dé tiempo a ir andando, y se muestra el siguiente que sí coges
- ✅ App más fluida: versión optimizada (R8) en vez de la de depuración; el planificador se rehace cuando llega un horario nuevo

### Fase 4 · Viaje en curso, avisos y widgets ✅ (v0.9.0)
- ✅ **Tu viaje** (botón Empezar): servicio en primer plano con notificación fija y barra de progreso ("Camina hasta…", "Espera el 10", "Quedan 3 paradas", "Bájate en la próxima"), también en la pantalla de bloqueo; tarjeta "Tu viaje en curso" en Ir a
- ✅ Avisos con vibración: "¡Sal ya!", "Tu bus llega en X min" (margen de Ajustes), "No llegas al X de ahora" con el siguiente que pasa, "Bájate en la próxima" y "Has llegado"
- ✅ Si te sales del camino a pie, se recalcula ese tramo desde donde estás
- ✅ Permisos pedidos al pulsar Empezar (ubicación y notificaciones); en Ajustes, accesos a notificaciones y ahorro de batería
- ✅ **Widgets:** Parada pequeño, mediano y grande, **Tu viaje** y **Trayecto** (de Mis trayectos), con botón ⟳ y actualización cada 30 min y al salir de la app
- ✅ Pestaña **Widgets** con vista previa y "Añadir a la pantalla de inicio"
- ✅ **Accesos directos** del icono: Casa, Trabajo y Parada cercana
- ✅ **Avisos de Vitrasa** (datos.vigo.org): banner en Ir a, en la línea, en la parada y en las rutas; **calles cortadas** con mapa, y aviso si un corte está a menos de 60 m del recorrido de tu bus

### Repaso de fases 1, 2 y 3 ✅
- ✅ La guía detecta mejor cuándo ya estás en la parada (espera) y cuándo has llegado
- ✅ El planificador se rehace cuando llega un horario nuevo
- ✅ Fuentes de datos completas en Ajustes
- ✅ (v0.9.1) El buscador de rutas recuerda el último origen y destino
- ✅ (v0.9.1) Botón de mi ubicación en todos los mapas
- ✅ (v0.9.1) Tocar un bus en el mapa abre su línea
- Ya estaban: "Programado" cuando falla el directo e invertir origen y destino

### v0.9.2 · Pedido tras ver la 0.9.1 ✅
- ✅ Notificación de Tu viaje con el color del tema: línea, "Pasa por… (nº)", minutos en directo grandes, paradas del bus en puntos, "Espera en la parada" y hora de llegada
- ✅ "Sal a las HH:MM" cuando aún sobra tiempo antes de que pase el bus, y aviso "¡Sal ya!" cuando llega la hora
- ✅ Detalle de la ruta: mapa a pantalla completa con panel deslizable (barrita para subir y bajar); fuera los botones + y −
- ✅ Widgets nuevos: Cerca de ti y Tus paradas

### v1.0.0 · Estética y fluidez ✅
- ✅ Animación de arranque con el yin-yang de dragones (gira, ondas de luz, chispas y LEVIATAN letra a letra) cada vez que abres la app desde cero; se salta tocando
- ✅ Transiciones entre pantallas (deslizar + fundido) y entre pestañas (fundido)
- ✅ Tarjetas que aparecen suavemente, minutos de la parada que cambian como un marcador, panel de guía animado

### v1.0.1 ✅
- ✅ Widgets con el degradado del tema, borde de acento y el yin-yang de dragones como marca de agua
- ✅ Widget Tu viaje con el mismo diseño que la notificación (línea, minutos, paradas en puntos, llegada)
- ✅ "¡Sal ya!" suena y vibra (canal propio)

### v1.1.0 · Temas temáticos y directo al segundo ✅
- ✅ Temas temáticos (homenaje con arte propio, sin personajes ni logos oficiales), cada uno en claro y oscuro:
  - **Llaves y corazones:** Corona, Crepúsculo, Viento. Adornos: llaves, estrellas, corazones, coronas, ojos amarillos en la sombra
  - **Héroe del tiempo:** Héroe, Esmeralda, Zafiro, Rubí. Adornos: tres triángulos dorados, gemas verde/azul/roja, hojas, gotas, llamas
  - **Velocidad:** Supersónico, Sombra, Zorro, Guardián, Metal. Adornos: anillos dorados, líneas de velocidad, siete gemas, ojo rojo de robot
- ✅ Adornos en el fondo de las pantallas, en la esquina de las tarjetas y junto al título; widgets y notificación con los colores de cada tema
- ✅ Animación de arranque nueva: el yin-yang gira sin parar con dos estelas (yin y yang) y los adornos del tema en órbita
- ✅ Directo cada 10 s (el Concello recalcula cada 30–60 s) con cuenta atrás segundo a segundo
- ✅ Arreglo: «Aún no hace falta salir» con el bus a 1 min (la guía se recalcula cada 10 s y tras cada directo)

### v1.1.1 · Directo y avisos más precisos ✅
- ✅ QR en vertical
- ✅ Directo cada 10 s en paradas, rutas y viaje (15 s en listas y mapa de línea); lo guardado se descuenta con el tiempo y si tiene más de 3 min no se enseña
- ✅ Buses que avanzan solos por el mapa entre lecturas: velocidad prevista con los metros y minutos del directo, afinada con lo que el bus se ha movido de verdad, sin pasar de la parada ni retroceder
- ✅ «Sal a las» / «¡Sal ya!»: tiempo andando por las calles desde tu ubicación (1,2 m/s por las cuestas; +35 % si solo hay línea recta) y 1,5 min de margen

### v1.1.2 · Viaje que sigue al bus ✅
- ✅ Detecta que vas en el bus también si coges uno antes del previsto (te mueves en vehículo encima de su recorrido) y no lo pierde al pararse en cada parada
- ✅ GPS sin mínimo de distancia, widget de Tu viaje cada 5 s: la barra y la parada avanzan al momento
- ✅ Mismo cálculo en panel, notificación y widget; la cabecera muestra el plan («Plan: salida… · llegada…») para no confundir con «Sal a las»
- ✅ Panel deslizable con barrita también en «por dónde viene tu bus»; en la ruta el panel recogido deja ver casi todo el mapa
- ✅ Mapa de la ruta: con el mapa alejado solo puntos en las paradas; los chocobos salen al acercar

### v1.1.3 ✅
- ✅ Tu viaje sigue el bus de tu plan en el directo (el más cercano a su hora), no el primero de la línea que pase: se acabó el «ya» con 16 min de margen

### v1.2.0 · Idiomas, notas del parche y extras ✅
- Idiomas: español, inglés y portugués (Ajustes › Idioma, o el del móvil). Gallego descartado.
- Notas del parche en Ajustes: versión actual y todas las anteriores.
- Historial y estadísticas: viajes, líneas y paradas más usadas, tiempo esperando y en el bus.
- Accesibilidad: TalkBack en minutos y paradas, texto grande, paradas marcadas accesibles.
- Atajos «Llévame a casa / al trabajo» desde el icono, que abren directamente la mejor ruta.
- Modo sin conexión: aviso en pantalla y horarios guardados en el móvil.

### Fase 5 · Extras
- ✅ (v1.0.0) **Escanear QR** de la parada (pestaña Paradas)
- ✅ (v1.0.0) **Compartir llegada** por WhatsApp o cualquier app (detalle de la ruta)
- ✅ (v1.0.0) **Rutas con lluvia:** si llueve en Vigo (Open-Meteo), primero las de menos andar
- **Interurbanos** de la Xunta: pendiente de encontrar una fuente de datos que la app pueda leer
- **Saldo de la tarjeta de Vitrasa:** no hay forma pública de consultarlo
- **Idioma gallego:** pendiente (hay que sacar todos los textos de la app a traducciones)
- Street View: descartado (es de Google)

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

## Decisiones
- 2026-12-17: mapas y navegación solo con OpenStreetMap + MapLibre (sin Google ni claves de pago). Calles y portales: CartoCiudad + OpenStreetMap; rutas a pie: OSRM de OpenStreetMap.
