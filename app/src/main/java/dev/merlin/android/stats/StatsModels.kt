package dev.merlin.android.stats

import java.util.TimeZone
import kotlinx.serialization.Serializable

/**
 * Lesestatistik von merlin-server (`core/src/Api/StatsApi.php`). [StatsContext] beschreibt Gerät,
 * Zeitpunkt und – nur wenn Orte eingeschaltet sind – Standort einer Aktion.
 */
@Serializable
data class StatsContext(
    val client: String,
    /** Minuten östlich von UTC. */
    val tzOffset: Int,
    /** Unix-Sekunden, für nachgeholte Offline-Aktionen. */
    val occurredAt: Long? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    /** Meter. */
    val accuracy: Double? = null,
) {
    companion object {
        fun now(): StatsContext = StatsContext(
            client = "android",
            tzOffset = TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000,
            occurredAt = System.currentTimeMillis() / 1000,
        )
    }
}

/** `read` (Lesesitzung) oder `locate` (Standort zu `save`/`archive` nachreichen). */
@Serializable
data class StatsEvent(
    val type: String,
    val articleId: Int,
    val context: StatsContext,
    val eventType: String? = null,
    val duration: Int? = null,
    val progress: Float? = null,
    /** Gegen doppeltes Senden. */
    val key: String? = null,
)

@Serializable
data class StatsEventsBody(val events: List<StatsEvent>)

@Serializable
data class StatsEventsResponse(val accepted: Int = 0)

@Serializable
data class ArchiveBody(val context: StatsContext? = null)

@Serializable
data class StatsEnabledBody(val statsEnabled: Boolean)

@Serializable
data class StatsReport(
    val enabled: Boolean = true,
    val totals: Totals = Totals(),
    val sites: List<Site> = emptyList(),
    val tags: List<Count> = emptyList(),
    val authors: List<Count> = emptyList(),
    val media: List<Count> = emptyList(),
    val clients: List<Count> = emptyList(),
    val heatmap: Heatmap = Heatmap(),
    val timeline: Timeline = Timeline(),
    val pile: Pile = Pile(),
    val lag: Lag = Lag(),
    val dropoff: List<DropOff> = emptyList(),
    val places: Places = Places(),
) {
    @Serializable
    data class Totals(
        val saved: Int = 0,
        val opened: Int = 0,
        val finished: Int = 0,
        val archived: Int = 0,
        val readSeconds: Int = 0,
    )

    @Serializable
    data class Site(
        val domain: String,
        val saved: Int = 0,
        val opened: Int = 0,
        val finished: Int = 0,
        val unread: Int = 0,
        val seconds: Int = 0,
        val paywalled: Int = 0,
        val favorites: Int = 0,
        val highlights: Int = 0,
        val comments: Int = 0,
    )

    @Serializable
    data class Count(val name: String, val count: Int)

    @Serializable
    data class Heatmap(
        val save: List<List<Int>> = emptyList(),
        val read: List<List<Int>> = emptyList(),
        val archive: List<List<Int>> = emptyList(),
    )

    @Serializable
    data class Timeline(val points: List<Point> = emptyList())

    @Serializable
    data class Point(val date: String, val saved: Int = 0, val opened: Int = 0, val archived: Int = 0, val open: Int = 0)

    @Serializable
    data class Pile(val open: Int = 0, val oldestDays: Int = 0, val openMinutes: Int = 0)

    @Serializable
    data class Lag(
        val saveToReadDays: Double? = null,
        val saveToArchiveDays: Double? = null,
        val publishToSaveDays: Double? = null,
    )

    @Serializable
    data class DropOff(val length: String, val count: Int = 0, val progress: Double = 0.0)

    @Serializable
    data class Places(
        val hasLocations: Boolean = false,
        val list: List<Spot> = emptyList(),
        val named: List<NamedPlace> = emptyList(),
    )

    /** Eigener Ort oder Häufung von Standorten. */
    @Serializable
    data class Spot(
        val placeId: Int? = null,
        val name: String? = null,
        val lat: Double,
        val lon: Double,
        val save: Int = 0,
        val read: Int = 0,
        val archive: Int = 0,
        val seconds: Int = 0,
        val sites: List<Count> = emptyList(),
    )

    @Serializable
    data class NamedPlace(val id: Int, val name: String, val lat: Double, val lon: Double, val radius: Int)
}

@Serializable
data class PlaceBody(val name: String, val lat: Double, val lon: Double, val radius: Int)
