package io.github.kail3.fhemgo.core.designsystem.component

/**
 * FHEM's answer to a command, cut to what fits into a snackbar.
 *
 * [details] holds the allowed commands that [summary] leaves out, one per line;
 * null if nothing was left out.
 */
internal data class CommandMessage(val summary: String, val details: String?)

/**
 * Shortens `Unknown argument …, choose one of …`: the list names every command of
 * the device and would cover half the screen.
 *
 * FHEM itself finds the list of commands by this wording (`getAllSets` in
 * `fhem.pl`), so modules keep to it. Any other answer stays as it is, and so does
 * a short one. A command for several devices is answered with one line per device.
 */
internal fun commandMessage(answer: String): CommandMessage {
    val text = answer.trim()
    val lines = text.lines()
    val firstList = lines.indexOfFirst { CHOICES.matches(it) }
    if (text.length <= LONG_MESSAGE || firstList < 0) return CommandMessage(text.take(MAX_MESSAGE_LENGTH), null)

    val matches = lines.map { CHOICES.matchEntire(it) }
    val headlines = matches.mapNotNull { match -> match?.headline }
    val details = lines.zip(matches).drop(firstList).map { (line, match) ->
        when {
            match == null -> line
            headlines.size == 1 -> match.commands
            else -> "${match.headline}\n${match.commands}\n"
        }
    }
    return CommandMessage(
        summary = (lines.take(firstList) + headlines).distinct().joinToString("\n").take(MAX_MESSAGE_LENGTH),
        details = details.joinToString("\n").trim().ifEmpty { null },
    )
}

private val MatchResult.headline: String
    get() = groupValues[1]

/** The names only; the widget after the colon (`pct:slider,0,1,100`) means nothing to the user. */
private val MatchResult.commands: String
    get() = groupValues[2].split(WHITESPACE)
        .map { it.substringBefore(':') }
        .filter { it.isNotEmpty() }
        .distinct()
        .joinToString("\n")

private val CHOICES = Regex("""(.*unknown.*?)[\s,;:.]*choose one of(?:\s+(.*))?""", RegexOption.IGNORE_CASE)
private val WHITESPACE = Regex("""\s+""")

private const val MAX_MESSAGE_LENGTH = 400

/** Up to this length a message fits into two lines and is read quickly. */
internal const val LONG_MESSAGE = 60
