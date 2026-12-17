# Plan de Leviatan

App Android personal de buses de Vigo. Todo gratis, sin anuncios, sin servidor. Nombre, logo y diseño propios: las capturas de otras apps solo sirven como referencia de funciones.

## Estructura de la app

Barra inferior con 5 pestañas y los ajustes en un engranaje arriba a la derecha.

| Pestaña | Qué lleva |
|---|---|
| **Ir a** (inicio) | Saludo y fecha · buscador "¿A dónde vas?" · atajos *Desde tu ubicación*, *Salir ahora*, *Casa*, *Trabajo* · banner de avisos de transporte · **Tus paradas** (favoritas con minutos en directo) · **Mis trayectos** (rutas guardadas con el siguiente bus) · **A tu lado** (parada más cercana) |
| **Mapa** | Todas las paradas · indicador *En directo* · tarjeta flotante **Lo más cercano** (distancia, minutos a pie y próximos buses) · mi ubicación · recorridos y buses (fase 2) |
| **Paradas** | Buscador "Calle, parada o número" · **Paradas cerca de ti** en tarjetas con número y líneas · botón **Escanear QR** |
| **Líneas** | Buscador por número o nombre · lista con la chapa de color de cada línea · entrada **Interurbanos** (Cangas, Moaña, Redondela, Baiona…) |
| **Widgets** | Vista previa de cada widget y botón **Añadir a la pantalla de inicio** |

## Fases

### Fase 1 · Base ✅ (subida, pendiente de probar en el móvil)
- Pantalla de parada: cuenta atrás gigante, barra del bus acercándose, demás buses y horario programado
- Directo cada 20 s, horarios GTFS descargados en el móvil
- Mapa con paradas, cercanas, buscador, favoritas
- Tema claro / oscuro / automático

### Fase 1b · Nueva estructura (siguiente)
- Pasar a las 5 pestañas de arriba
- Pantalla **Ir a** con Tus paradas y A tu lado (el buscador de destino se activa en la fase 3)
- Mapa con indicador *En directo* y tarjeta **Lo más cercano**
- Pestaña **Paradas** con tarjetas de cercanas y buscador unificado
- Pestaña **Líneas** con buscador y lista de colores
- Ajustes en el engranaje

### Fase 2 · Líneas y buses en el mapa
- Detalle de línea: recorrido en el mapa, paradas en orden y horarios
- Buses moviéndose sobre el trazado (posición estimada con los metros del directo)
- Ver todas las líneas que pasan por una parada desde el mapa

### Fase 3 · Rutas tipo Moovit
- Buscador **¿A dónde vas?** con calles, sitios y paradas
- Atajos *Desde tu ubicación*, *Salir ahora / Salir a las / Llegar antes de*, *Casa*, *Trabajo*
- Rutas con transbordos: hora de salida y llegada, número de cada bus, dónde subir y bajar, paradas y minutos a pie
- *Andar menos* / *menos transbordos*, comparar rutas en el mapa
- **Mis trayectos**: guardar una ruta con el marcador y verla en Ir a con el siguiente bus

### Fase 4 · Viaje en curso, avisos y widgets
- Botón **Voy a hacerla** que activa **Tu viaje**: "Bájate en X", hora de llegada, paradas que faltan y barra origen → destino
- Viaje en la pantalla de bloqueo y aviso "bájate en la próxima"
- Avisos "sal ya", "tu bus está a 5 min" y transbordo justo con plan B
- Widgets **Parada** (próximos buses de una favorita) y **Tu viaje**, más **Paradas cercanas** y **Trayecto habitual**
- Pestaña **Widgets** con vista previa y "Añadir a la pantalla de inicio"

### Fase 5 · Extras
- **Escanear QR** de la parada
- **Avisos de transporte** (desvíos y obras) con banner en Ir a; falta confirmar la fuente
- **Interurbanos** de la Xunta (Cangas, Moaña, Redondela, Baiona…), solo horarios
- Rutas que tienen en cuenta la lluvia, compartir llegada por WhatsApp, Street View de la parada, gallego

## Fuera por ahora
Búsqueda con IA, ubicación compartida en vivo (necesita servidor), pago de billetes.
