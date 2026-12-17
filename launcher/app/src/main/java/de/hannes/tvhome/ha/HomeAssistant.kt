package de.hannes.tvhome.ha

import android.content.Context
import android.widget.Toast
import de.hannes.tvhome.net.Http
import de.hannes.tvhome.net.HttpException
import de.hannes.tvhome.secure.TokenVault
import de.hannes.tvhome.settings.Prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class HaEntity(val id: String, val name: String, val state: String, val deviceClass: String) {
    val domain get() = id.substringBefore('.')
}

/**
 * Home Assistant via its official REST API (developers.home-assistant.io/docs/api/rest) with a
 * long-lived access token. No background connection: requests only happen when you press a mapped
 * key or open the settings.
 */
class HomeAssistant(private val ctx: Context, private val prefs: Prefs, private val vault: TokenVault, private val scope: CoroutineScope) {
    var server: String
        get() = prefs.str("ha.server", "")
        set(v) {
            val t = v.trim().trimEnd('/')
            val url = if (t.isEmpty() || t.contains("://")) t else "http://$t"
            // Never send a stored token to a different server than the one it was entered for.
            if (url != server) vault.put(TOKEN, null)
            prefs.setStr("ha.server", url)
        }
    val hasToken get() = vault.has(TOKEN)
    fun setToken(v: String) = vault.put(TOKEN, v.filterNot { it.isWhitespace() })
    var showResult: Boolean
        get() = prefs.str("ha.showResult", "1") == "1"
        set(v) = prefs.setStr("ha.showResult", if (v) "1" else "0")

    fun isConfigured() = server.isNotEmpty() && hasToken
    fun disconnect() { vault.put(TOKEN, null); prefs.setStr("ha.server", "") }

    private suspend fun request(path: String, method: String = "GET", body: String? = null): String {
        val token = vault.get(TOKEN) ?: throw IllegalStateException("Kein Zugangstoken eingetragen")
        return Http.request("$server/api/$path", method, mapOf("Authorization" to "Bearer $token"), body, timeoutMs = 8_000)
    }

    /** Name of the installation; throws if address or token are wrong. */
    suspend fun check(): String = JSONObject(request("config")).optString("location_name").ifEmpty { "Home Assistant" }

    /** All entities a key can control, sorted by name. */
    suspend fun entities(): List<HaEntity> {
        val raw = request("states")
        return withContext(Dispatchers.Default) {
            val a = JSONArray(raw)
            (0 until a.length()).map { a.getJSONObject(it) }.mapNotNull { o ->
                val id = o.getString("entity_id")
                if (id.substringBefore('.') !in HaAction.domains) return@mapNotNull null
                val at = o.optJSONObject("attributes")
                HaEntity(id, at?.optString("friendly_name").orEmpty().ifEmpty { id }, o.optString("state"), at?.optString("device_class").orEmpty())
            }.sortedBy { it.name.lowercase() }
        }
    }

    /** Remembers the name so the key list can show it without asking the server. */
    fun rememberName(e: HaEntity) = prefs.setStr("ha.name.${e.id}", e.name)
    private fun nameOf(id: String) = prefs.str("ha.name.$id", id)

    fun label(action: HaAction): String {
        val cmd = HaAction.commands(action.domain).firstOrNull { it.id == action.command }?.label ?: action.command
        return "${nameOf(action.entityId)}: $cmd"
    }

    /** Fires the action and reports the result as a short message. */
    fun run(action: HaAction): Boolean {
        val call = action.call()
        if (call == null || !isConfigured()) { toast("Home Assistant ist nicht eingerichtet."); return false }
        scope.launch {
            try {
                val changed = JSONArray(request("services/${call.domain}/${call.service}", "POST", call.body).ifBlank { "[]" })
                if (!showResult) return@launch
                val state = (0 until changed.length()).map { changed.getJSONObject(it) }
                    .firstOrNull { it.optString("entity_id") == action.entityId }?.optString("state")
                    ?.takeIf { action.domain !in STATELESS }?.let(HaAction::stateLabel).orEmpty()
                toast(nameOf(action.entityId) + if (state.isEmpty()) ": ausgelöst" else ": $state")
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { toast("Home Assistant: ${errorText(e)}") }
        }
        return true
    }

    fun errorText(e: Exception): String = when (e) {
        is HttpException -> when (e.code) {
            401 -> "Zugangstoken ungültig"
            403 -> "Zugriff verweigert"
            400, 404 -> "Gerät oder Dienst nicht gefunden"
            else -> "Serverfehler ${e.code}"
        }
        is java.net.SocketTimeoutException, is java.net.ConnectException, is java.net.NoRouteToHostException -> "nicht erreichbar"
        is java.net.UnknownHostException -> "Adresse nicht gefunden"
        is javax.net.ssl.SSLException -> "Zertifikat nicht gültig"
        is org.json.JSONException -> "unerwartete Antwort, Adresse prüfen"
        else -> e.message?.take(120) ?: "Fehler"
    }

    private fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()

    private companion object {
        const val TOKEN = "ha.token"
        /** Their state is only a timestamp. */
        val STATELESS = setOf("scene", "button", "input_button", "script", "automation")
    }
}
