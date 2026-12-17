package de.hannes.tvhome.settings

/** Declarative model for the settings panel (rendered by [SettingsActivity]). */
sealed class Item {
    data class Header(val title: String) : Item()
    data class Info(val title: String, val text: String) : Item()
    data class Nav(val title: String, val summary: () -> String = { "" }, val screen: () -> Screen) : Item()
    data class Toggle(val title: String, val summary: String = "", val get: () -> Boolean, val set: (Boolean) -> Unit) : Item()
    /** Opens a sub-list with radio buttons. */
    data class Choice(val title: String, val options: () -> List<Pair<String, String>>, val get: () -> String, val set: (String) -> Unit,
                      val note: String = "") : Item()
    /** Left/right change the value. */
    data class Slider(val title: String, val min: Int, val max: Int, val step: Int, val get: () -> Int, val set: (Int) -> Unit,
                      val format: (Int) -> String = { it.toString() }) : Item()
    data class Action(val title: String, val summary: () -> String = { "" }, val run: () -> Unit) : Item()
    /** Single-line text entry in a dialog. */
    data class TextInput(val title: String, val hint: String, val get: () -> String, val set: (String) -> Unit,
                         val secret: Boolean = false, val note: String = "", val empty: String = "nicht gesetzt") : Item()
}

class Screen(val title: String, val subtitle: String = "", val items: () -> List<Item>)
