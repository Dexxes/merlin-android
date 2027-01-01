package dev.merlin.android.update

/** Vergleicht Versionsnamen wie `1.0.2` Stelle für Stelle als Zahlen; fehlende Stellen zählen als 0. */
fun isNewerVersion(candidate: String, installed: String): Boolean {
    fun parts(version: String) = version.substringBefore('-').split('.').map { it.toIntOrNull() }
    val new = parts(candidate)
    val old = parts(installed)
    if (new.any { it == null }) return false
    for (i in 0 until maxOf(new.size, old.size)) {
        val a = new.getOrNull(i) ?: 0
        val b = old.getOrNull(i) ?: 0
        if (a != b) return a > b
    }
    return false
}
