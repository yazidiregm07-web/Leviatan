# Leviatan

App Android personal para moverse en bus por Vigo: tiempos de Vitrasa en directo, mapa de paradas, cercanas, buscador y favoritas. Todo funciona en el móvil, sin servidor ni cuentas.

## Instalar en el móvil

1. Abre en el móvil la **[última release](../../releases/latest)** y descarga `leviatan-X.Y.Z.apk`. Cada versión tiene su propia release, así que las anteriores siguen disponibles.
2. Ábrelo y permite "instalar apps de origen desconocido" cuando Android lo pida.
3. Cada versión nueva se instala encima de la anterior sin perder favoritas.

También puedes abrir el proyecto en Android Studio y pulsar **Run** con el móvil conectado por USB.

## Datos

- **Directo:** `datos.vigo.org/vci_api_app/api2.jsp` (minutos y metros de cada bus por parada).
- **Horarios y paradas:** GTFS de Vitrasa del Concello de Vigo (`datos.vigo.org/data/transporte/gtfs_vigo.zip`). Solo cubre los próximos ~2 días, así que la app lo descarga y lo convierte en una base SQLite en el propio móvil, y lo renueva sola (con datos móviles solo si los horarios ya no cubren hoy).
- **Mapa:** MapLibre con teselas de OpenFreeMap (© OpenStreetMap).

## Estructura

| Carpeta | Qué hay |
|---|---|
| `data/` | GTFS → SQLite (`GtfsStore`), directo (`LiveApi`), repositorio, ubicación y preferencias |
| `ui/stop/` | Pantalla de parada: cuenta atrás grande, barra del bus acercándose, demás líneas y horario |
| `ui/map/` | Mapa con todas las paradas |
| `ui/lists/` | Cercanas, buscador y favoritas |
| `ui/settings/` | Tema claro/oscuro/automático y estado de los horarios |

## Hoja de ruta

1. **Base** (esta versión): parada en directo, mapa, cercanas, buscador, favoritas, temas.
2. Líneas, recorridos y buses en el mapa.
3. Rutas con transbordos tipo Moovit.
4. Viaje en curso, avisos y widgets.
5. Extras: QR, desvíos, interurbanos, lluvia, compartir.

Compilar: `./gradlew assembleDebug` (JDK 17+, SDK con `platforms;android-37.2`).
