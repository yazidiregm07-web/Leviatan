<p align="center">
  <img src="app/src/main/res/drawable-nodpi/logo.png" width="128" alt="Logo de Leviatan: yin-yang de dragones">
</p>

<h1 align="center">Leviatan</h1>

<p align="center">
  App Android nativa para moverse en bus por Vigo: tiempos de Vitrasa en directo, rutas con transbordos y navegación a pie.<br>
  Todo se calcula en el móvil, sin servidor, sin cuentas y sin Google.
</p>

<p align="center">
  <a href="../../actions/workflows/android.yml"><img src="../../actions/workflows/android.yml/badge.svg" alt="Compilación"></a>
  <a href="../../releases/latest"><img src="https://img.shields.io/github/v/release/yazidiregm07-web/leviatan?label=APK" alt="Última versión"></a>
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin + Compose">
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/mapas-OpenStreetMap%20%2B%20MapLibre-7EBC6F" alt="OpenStreetMap + MapLibre">
</p>

---

## Qué hace

- **Parada en directo:** cuenta atrás grande del próximo bus, barra del bus acercándose y el resto de líneas debajo, con el horario completo del día.
- **Rutas de puerta a puerta:** escribes una dirección real (calle y portal) y calcula opciones con hasta 2 transbordos, ordenadas por *Mejores* o *Menos trasbordos*, con *Salir a* / *Llegar antes de*.
- **Navegación:** tramos a pie por calles reales con indicaciones, y la ruta dibujada sobre el mapa.
- **Mapa:** todas las paradas, recorridos de cada línea y buses en circulación.
- **Inicio personal:** paradas favoritas con minutos en directo, parada más cercana, Casa y Trabajo.
- **Temas:** Vaporwave (por defecto), Pinheiro, Azules, Rojos, Blanco y Negro, en claro y oscuro.
- **Copia de seguridad** de favoritas y ajustes en JSON.

## Cómo está hecha

| | |
|---|---|
| **Lenguaje y UI** | Kotlin, Jetpack Compose, Material 3, Navigation Compose |
| **Mapas** | MapLibre Android con teselas de OpenFreeMap (datos © OpenStreetMap) |
| **Horarios** | GTFS de Vitrasa convertido a SQLite en el propio móvil (`GtfsStore`) |
| **Motor de rutas** | Algoritmo **RAPTOR** implementado desde cero (`Router.kt`), ~15 ms por búsqueda en el móvil |
| **Direcciones** | CartoCiudad (portales oficiales del IGN) + Photon (OpenStreetMap) |
| **Rutas a pie** | OSRM de OpenStreetMap |
| **Asincronía** | Kotlin Coroutines + ViewModel |
| **CI/CD** | GitHub Actions: tests, APK y una release nueva por cada versión |

Unas 7.800 líneas de Kotlin, con tests unitarios del enrutador y de los parsers.

### Decisiones interesantes

- **Sin servidor.** El GTFS de Vitrasa solo cubre unos 2 días y se regenera a diario, así que la app lo descarga (~20 MB), lo indexa en SQLite y lo renueva sola (con datos móviles solo si los horarios ya no cubren hoy).
- **Días sin horario publicado.** Si el GTFS aún no incluye el día de hoy, la app usa un día equivalente y lo avisa, mientras los minutos en directo siguen siendo reales.
- **Solo datos abiertos.** Nada de Google ni APIs de pago: mapas, direcciones y caminos salen de OpenStreetMap, el IGN y el Concello de Vigo.

## Estructura

```
app/src/main/java/app/leviatan/
├── data/         GTFS → SQLite, directo, RAPTOR, geocodificador, rutas a pie, preferencias
└── ui/
    ├── home/     Pestaña «Ir a»: inicio, Casa/Trabajo y sitios
    ├── trip/     Buscador de rutas y detalle del viaje
    ├── stop/     Pantalla de parada y llegadas
    ├── map/      Mapa de paradas, líneas y buses
    ├── lines/    Líneas y recorridos
    ├── lists/    Paradas cercanas, buscador y favoritas
    ├── settings/ Ajustes, temas y copia de seguridad
    ├── theme/    Paletas de colores
    └── components/ Piezas reutilizables (buscador, horarios…)
```

El plan completo por fases está en [`docs/PLAN.md`](docs/PLAN.md).

## Instalar

1. Descarga `leviatan-X.Y.Z.apk` desde la **[última release](../../releases/latest)**. Cada versión tiene su propia release.
2. Ábrelo en el móvil y permite instalar apps de origen desconocido.
3. Las versiones nuevas se instalan encima sin perder favoritas.

## Compilar

Requiere JDK 17+ y el SDK de Android con `platforms;android-37.2`.

```bash
./gradlew testDebugUnitTest   # tests
./gradlew assembleDebug       # APK en app/build/outputs/apk/debug/
```

## Hoja de ruta

- [x] **Fase 1:** parada en directo, mapa, cercanas, buscador, favoritas y temas
- [x] **Fase 2:** líneas, recorridos y buses en el mapa
- [x] **Fase 3:** rutas con transbordos desde direcciones reales y tramos a pie
- [ ] **Fase 4:** navegación paso a paso, viaje en curso, avisos y widgets
- [ ] **Fase 5:** QR de parada, desvíos, interurbanos, lluvia, compartir

## Datos y créditos

- Tiempos en directo y GTFS: [datos abiertos del Concello de Vigo](https://datos.vigo.org) (Vitrasa).
- Mapa: © colaboradores de [OpenStreetMap](https://www.openstreetmap.org/copyright), teselas de [OpenFreeMap](https://openfreemap.org).
- Direcciones: [CartoCiudad](https://www.cartociudad.es) (IGN) y [Photon](https://photon.komoot.io).
- Rutas a pie: [OSRM](https://routing.openstreetmap.de).

Proyecto personal, sin relación con Vitrasa ni con el Concello de Vigo.

## Licencia

El código está bajo licencia [MIT](LICENSE). Las imágenes (logo e iconos de marcador) no están incluidas en esa licencia.
