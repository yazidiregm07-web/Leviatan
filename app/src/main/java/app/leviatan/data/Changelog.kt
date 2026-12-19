package app.leviatan.data

/** Notas del parche de cada versión, en español, inglés y portugués. La más nueva primero. */
data class Release(val version: String, val date: String, val es: List<String>, val en: List<String>, val pt: List<String>)

object Changelog {
    val releases = listOf(
        Release(
            "1.2.0", "19/12/2026",
            listOf(
                "Idiomas: español, inglés y portugués (Ajustes › Idioma).",
                "Notas del parche: esta pantalla, con todas las versiones.",
                "Historial y estadísticas: viajes, líneas más usadas, paradas más consultadas y tiempo esperando.",
                "Accesibilidad: texto grande, mejor lectura con TalkBack y paradas accesibles en silla de ruedas.",
                "«Llévame a casa / al trabajo» desde el icono: abre la ruta directamente.",
                "Sin conexión: aviso claro y horarios guardados en el móvil.",
            ),
            listOf(
                "Languages: Spanish, English and Portuguese (Settings › Language).",
                "Patch notes: this screen, with every version.",
                "History and statistics: trips, most used lines, most viewed stops and time waiting.",
                "Accessibility: large text, better TalkBack reading and wheelchair accessible stops.",
                "«Take me home / to work» from the icon: opens the route straight away.",
                "Offline: clear notice and timetables saved on the phone.",
            ),
            listOf(
                "Idiomas: espanhol, inglês e português (Definições › Idioma).",
                "Notas da versão: este ecrã, com todas as versões.",
                "Histórico e estatísticas: viagens, linhas mais usadas, paragens mais consultadas e tempo à espera.",
                "Acessibilidade: texto grande, melhor leitura com TalkBack e paragens acessíveis em cadeira de rodas.",
                "«Leva-me a casa / ao trabalho» a partir do ícone: abre a rota diretamente.",
                "Sem ligação: aviso claro e horários guardados no telemóvel.",
            ),
        ),
        Release(
            "1.1.3", "18/12/2026",
            listOf("Tu viaje sigue en el directo el bus de tu plan, no el primero de la línea que pase."),
            listOf("Your trip follows your planned bus in live data, not the first one of the line."),
            listOf("A tua viagem segue em tempo real o autocarro do teu plano, não o primeiro da linha."),
        ),
        Release(
            "1.1.2", "18/12/2026",
            listOf(
                "Detecta que vas en el bus, aunque cojas uno antes del previsto.",
                "La barra del viaje y del widget avanzan en tiempo real.",
                "Paneles deslizables con barrita; chocobos que no tapan la ruta.",
            ),
            listOf(
                "Detects when you're on the bus, even if you take an earlier one.",
                "The trip bar and widget move in real time.",
                "Sliding panels with a handle; chocobos no longer cover the route.",
            ),
            listOf(
                "Deteta que vais no autocarro, mesmo que apanhes um mais cedo.",
                "A barra da viagem e o widget avançam em tempo real.",
                "Painéis deslizantes com pega; os chocobos já não tapam a rota.",
            ),
        ),
        Release(
            "1.1.1", "18/12/2026",
            listOf(
                "QR en vertical.",
                "Directo cada 10 s sin datos viejos.",
                "Buses que avanzan por el mapa entre lecturas.",
                "«Sal ya» según la distancia real por calles.",
            ),
            listOf(
                "QR scanner in portrait.",
                "Live data every 10 s, no stale data.",
                "Buses move along the map between updates.",
                "«Leave now» based on the real walking distance.",
            ),
            listOf(
                "QR na vertical.",
                "Tempo real a cada 10 s sem dados antigos.",
                "Autocarros que avançam no mapa entre leituras.",
                "«Sai já» segundo a distância real pelas ruas.",
            ),
        ),
        Release(
            "1.1.0", "18/12/2026",
            listOf(
                "Temas temáticos: Llaves y corazones, Héroe del tiempo y Velocidad, con adornos dibujados.",
                "Nueva animación de arranque: el yin-yang girando con los dragones.",
                "Cuenta atrás segundo a segundo.",
            ),
            listOf(
                "Themed themes: Keys and hearts, Hero of time and Speed, with drawn decorations.",
                "New start animation: the yin-yang spinning with the dragons.",
                "Second-by-second countdown.",
            ),
            listOf(
                "Temas temáticos: Chaves e corações, Herói do tempo e Velocidade, com enfeites desenhados.",
                "Nova animação de arranque: o yin-yang a girar com os dragões.",
                "Contagem decrescente segundo a segundo.",
            ),
        ),
        Release(
            "1.0.1", "18/12/2026",
            listOf("Widgets con el estilo del tema y los dragones.", "«¡Sal ya!» suena y vibra."),
            listOf("Widgets with the theme style and the dragons.", "«Leave now!» rings and vibrates."),
            listOf("Widgets com o estilo do tema e os dragões.", "«Sai já!» toca e vibra."),
        ),
        Release(
            "1.0.0", "18/12/2026",
            listOf("Animación de inicio y transiciones suaves.", "Escanear QR de la parada.", "Compartir llegada.", "Rutas con lluvia."),
            listOf("Start animation and smooth transitions.", "Scan the stop's QR code.", "Share arrival.", "Rain-aware routes."),
            listOf("Animação de início e transições suaves.", "Ler o QR da paragem.", "Partilhar chegada.", "Rotas com chuva."),
        ),
        Release(
            "0.9.x", "18/12/2026",
            listOf("Tu viaje en segundo plano con avisos.", "Widgets de parada, viaje, trayecto, cerca de ti y favoritas.", "Avisos de Vitrasa y calles cortadas.", "Accesos directos."),
            listOf("Your trip in the background with alerts.", "Stop, trip, route, nearby and favourites widgets.", "Vitrasa alerts and road closures.", "App shortcuts."),
            listOf("A tua viagem em segundo plano com avisos.", "Widgets de paragem, viagem, trajeto, perto de ti e favoritos.", "Avisos da Vitrasa e ruas cortadas.", "Atalhos."),
        ),
        Release(
            "0.8.0", "18/12/2026",
            listOf("Arreglos para la primera prueba en la calle y app más fluida."),
            listOf("Fixes for the first street test and a smoother app."),
            listOf("Correções para o primeiro teste na rua e app mais fluida."),
        ),
        Release(
            "0.5 – 0.7", "17/12/2026",
            listOf("Rutas con trasbordos desde direcciones reales.", "Guía paso a paso.", "Tramos a pie por calles."),
            listOf("Routes with transfers from real addresses.", "Step-by-step guidance.", "Walking legs along streets."),
            listOf("Rotas com transbordos a partir de moradas reais.", "Guia passo a passo.", "Troços a pé pelas ruas."),
        ),
        Release(
            "0.1 – 0.4", "17/12/2026",
            listOf("Primera versión: paradas en directo, mapa, favoritas, líneas, horarios y temas."),
            listOf("First version: live stops, map, favourites, lines, timetables and themes."),
            listOf("Primeira versão: paragens em tempo real, mapa, favoritos, linhas, horários e temas."),
        ),
    )
}
