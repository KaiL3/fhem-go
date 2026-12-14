package de.kail3.fhem.app.core.fhem

/**
 * Builds FHEM command strings that are safe to send to FHEMWEB.
 *
 * FHEMWEB runs `cmd` through `AnalyzeCommandChain`, where `;` separates
 * commands. Device and command names are therefore validated against FHEM's
 * own naming rules, and every `;` in free-text values is doubled so that a
 * value can never start a second command (docs/02-fhem-interface.md, 2.7).
 */
object CommandBuilder {

    /** Same rule as `goodDeviceName` in fhem.pl. */
    private val deviceNamePattern = Regex("^[A-Za-z0-9._]+$")

    /** Set/get names follow the reading name rule (`goodReadingName`), e.g. `desired-temp`. */
    private val commandNamePattern = Regex("^[A-Za-z0-9._/-]+$")

    fun set(device: String, command: String, vararg arguments: String): String =
        build("set", device, command, arguments)

    fun get(device: String, command: String, vararg arguments: String): String =
        build("get", device, command, arguments)

    /** `jsonlist2` for all devices, or for a single device after a structural change. */
    fun jsonList2(device: String? = null): String =
        if (device == null) "jsonlist2" else "jsonlist2 ${requireDeviceName(device)}"

    fun isValidDeviceName(name: String): Boolean = deviceNamePattern.matches(name)

    fun isValidCommandName(name: String): Boolean = commandNamePattern.matches(name)

    private fun build(verb: String, device: String, command: String, arguments: Array<out String>): String {
        requireDeviceName(device)
        require(isValidCommandName(command)) { "Invalid command name: '$command'" }
        val parts = buildList {
            add(verb)
            add(device)
            add(command)
            arguments.mapTo(this) { escapeValue(it) }
        }
        return parts.joinToString(" ")
    }

    private fun requireDeviceName(device: String): String {
        require(isValidDeviceName(device)) { "Invalid device name: '$device'" }
        return device
    }

    private fun escapeValue(value: String): String {
        require('\n' !in value && '\r' !in value) { "Line breaks are not allowed in command values" }
        return value.replace(";", ";;")
    }
}
