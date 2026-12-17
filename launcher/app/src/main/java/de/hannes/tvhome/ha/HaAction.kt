package de.hannes.tvhome.ha

import org.json.JSONObject

/**
 * What a remote key can do with a Home Assistant entity, stored as "ha:<command>:<entity_id>".
 * Pure logic without Android or network (unit tested).
 *
 * Left out on purpose, because anyone holding the remote could use them: unlocking locks, opening
 * garage doors/gates/doors, and alarm panels.
 */
data class HaAction(val command: String, val entityId: String) {
    override fun toString() = "$PREFIX$command:$entityId"

    data class Command(val id: String, val label: String, val service: String, val data: Map<String, Any> = emptyMap())
    data class Call(val domain: String, val service: String, val body: String)

    val domain get() = entityId.substringBefore('.')

    /** REST call for this action, null if the domain does not offer the command. */
    fun call(): Call? {
        val c = commands(domain).firstOrNull { it.id == command } ?: return null
        val body = JSONObject().put("entity_id", entityId)
        c.data.forEach { (k, v) -> body.put(k, v) }
        return Call(domain, c.service, body.toString())
    }

    companion object {
        const val PREFIX = "ha:"
        private val entity = Regex("""[a-z0-9_]+\.[a-z0-9_]+""")

        fun parse(s: String): HaAction? {
            if (!s.startsWith(PREFIX)) return null
            val p = s.removePrefix(PREFIX).split(':', limit = 2)
            return if (p.size == 2 && p[0].isNotEmpty() && entity.matches(p[1])) HaAction(p[0], p[1]) else null
        }

        /** Domain -> heading, in the order shown in the settings. */
        val domains = linkedMapOf(
            "light" to "Lampen", "switch" to "Schalter und Steckdosen", "scene" to "Szenen", "script" to "Skripte",
            "automation" to "Automationen", "media_player" to "Medienplayer", "cover" to "Rollläden und Abdeckungen",
            "fan" to "Ventilatoren", "climate" to "Heizung und Klima", "vacuum" to "Saugroboter", "humidifier" to "Luftbefeuchter",
            "button" to "Tasten", "input_button" to "Helfer: Tasten", "input_boolean" to "Helfer: Schalter", "lock" to "Schlösser",
        )

        private val onOff = listOf(Command("on", "Einschalten", "turn_on"), Command("off", "Ausschalten", "turn_off"))
        private val toggle = Command("toggle", "Umschalten (an/aus)", "toggle")
        private val guardedCovers = setOf("garage", "gate", "door")

        fun commands(domain: String, deviceClass: String = ""): List<Command> = when (domain) {
            "light" -> listOf(toggle) + onOff + listOf(
                Command("brighter", "Heller (+20 %)", "turn_on", mapOf("brightness_step_pct" to 20)),
                Command("darker", "Dunkler (−20 %)", "turn_on", mapOf("brightness_step_pct" to -20)))
            "switch", "fan", "input_boolean", "humidifier" -> listOf(toggle) + onOff
            "climate" -> onOff
            "media_player" -> listOf(Command("playpause", "Wiedergabe/Pause", "media_play_pause"), toggle) + onOff
            "cover" -> {
                val close = Command("close", "Schließen", "close_cover")
                val stop = Command("stop", "Anhalten", "stop_cover")
                if (deviceClass in guardedCovers) listOf(close, stop)
                else listOf(Command("toggle", "Umschalten (auf/zu)", "toggle"), Command("open", "Öffnen", "open_cover"), close, stop)
            }
            "scene" -> listOf(Command("on", "Aktivieren", "turn_on"))
            "script" -> listOf(Command("on", "Starten", "turn_on"))
            "automation" -> listOf(Command("trigger", "Auslösen", "trigger"))
            "button", "input_button" -> listOf(Command("press", "Drücken", "press"))
            "vacuum" -> listOf(Command("start", "Saugen starten", "start"), Command("dock", "Zur Station", "return_to_base"))
            "lock" -> listOf(Command("lock", "Abschließen", "lock"))
            else -> emptyList()
        }

        fun stateLabel(state: String) = when (state) {
            "on" -> "an"; "off" -> "aus"; "open" -> "offen"; "closed" -> "geschlossen"; "opening" -> "öffnet"; "closing" -> "schließt"
            "playing" -> "Wiedergabe"; "paused" -> "Pause"; "idle" -> "bereit"; "locked" -> "abgeschlossen"; "unlocked" -> "offen"
            "unavailable" -> "nicht erreichbar"; "unknown" -> ""
            else -> state
        }
    }
}
