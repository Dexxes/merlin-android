package dev.merlin.android.tts

/** Startstelle für „Ab hier vorlesen“: Artikeltext ab dort und ungefähre Lage (0 bis 1). */
data class ReadAloudSpot(val from: String, val pos: Double)
