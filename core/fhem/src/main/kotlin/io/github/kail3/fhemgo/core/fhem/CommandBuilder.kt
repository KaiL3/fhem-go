package io.github.kail3.fhemgo.core.fhem

/**
 * Builds FHEM command strings that are safe to send to FHEMWEB.
 *
 * FHEMWEB runs `cmd` through `AnalyzeCommandChain`, where `;` separates
 * commands. Device and command names are therefore validated against FHEM's
 * own naming rules, and every `;` in free-text values is doubled so that a
 * value can never start a second command (docs/02-fhem-interface.md, 2.7).
 *
 * Values still pass through FHEM's set magic (`ReplaceSetMagic`), exactly as
 * when they are typed into FHEMWEB: `[device:reading]` is replaced and
 * `{(…)}` is evaluated as Perl. That is FHEM's documented behaviour for the
 * logged-in user, so values are not altered; the app only sends values the
 * user entered or chose.
 */
object CommandBuilder {

    /** Same rule as `goodDeviceName` in fhem.pl. */
    private val deviceNamePattern = Regex("^[A-Za-z0-9._]+$")

    /** Set/get names follow the reading name rule (`goodReadingName`), e.g. `desired-temp`. */
    private val commandNamePattern = Regex("^[A-Za-z0-9._/-]+$")

    /** `set <devspec> <value …>`; the devspec may name several devices, e.g. `Lamp,Socket` or `room=Kitchen`. */
    private val setCommandPattern = Regex("^set\\s+[^\\s;{}]+\\s+\\S.*$")

    private val timestampPattern = Regex("^\\d{4}-\\d{2}-\\d{2}_\\d{2}:\\d{2}:\\d{2}$")

    fun set(device: String, command: String, vararg arguments: String): String =
        build("set", device, command, arguments)

    fun get(device: String, command: String, vararg arguments: String): String =
        build("get", device, command, arguments)

    /**
     * `set <device> <value>` for a set command without a name, such as
     * `setList :slider,0,1,100` of a dummy, which stores the value as its state.
     */
    fun setValue(device: String, value: String): String {
        requireDeviceName(device)
        require(value.isNotBlank()) { "The value must not be empty" }
        return "set $device ${escapeValue(value)}"
    }

    /**
     * The `set` commands of a line the user wrote for a command tile (DSH-01),
     * separated by `;` as in FHEM; `;;` stands for a semicolon within a value
     * and stays doubled. Anything but `set` is refused: other commands and
     * Perl are left to the command console (docs/04-security.md, 4.6).
     */
    fun setCommands(line: String): List<String> {
        require(line.none { it.isISOControl() }) { "Line breaks are not allowed in commands" }
        val commands = line.replace(";;", ESCAPED_SEMICOLON)
            .split(';')
            .map { it.replace(ESCAPED_SEMICOLON, ";;").trim() }
            .filter { it.isNotEmpty() }
        require(commands.isNotEmpty()) { "The command must not be empty" }
        require(commands.all { setCommandPattern.matches(it) }) { "Only set commands are allowed" }
        return commands
    }

    /** `get <device> ?`: FHEM answers with the list of the device's get commands. */
    fun getChoices(device: String): String = "get ${requireDeviceName(device)} ?"

    /**
     * `get <source> <file> - <from> <to> <specs…>`: the data of a plot
     * (docs/06-charts.md, 6.4). The specs come from the instance's own
     * `.gplot` file and are sent as FHEMWEB sends them.
     */
    fun getLogData(source: String, file: String, from: String, to: String, specs: List<String>): String {
        requireDeviceName(source)
        require(file.isNotEmpty() && file.none { it.isWhitespace() || it == ';' }) { "Invalid log file: '$file'" }
        require(timestampPattern.matches(from) && timestampPattern.matches(to)) { "Invalid time range" }
        require(specs.isNotEmpty() && specs.none { spec -> spec.isEmpty() || spec.any { it.isWhitespace() } }) { "Invalid column spec" }
        return (listOf("get", source, file, "-", from, to) + specs.map { escapeValue(it) }).joinToString(" ")
    }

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

    /** Stands for `;;` while a line is split; the line itself cannot contain it. */
    private const val ESCAPED_SEMICOLON = "\u0000"
}
