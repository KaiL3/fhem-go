package io.github.kail3.fhemgo.core.fhem.presentation

import io.github.kail3.fhemgo.core.fhem.isIconName
import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.model.DeviceOutline
import io.github.kail3.fhemgo.core.model.GroupOutline
import io.github.kail3.fhemgo.core.model.HomeStructure
import io.github.kail3.fhemgo.core.model.RoomOutline
import io.github.kail3.fhemgo.core.model.StateIcon
import io.github.kail3.fhemgo.core.model.displayName

/**
 * Builds rooms and groups the way FHEMWEB does (`FW_updateHashes`,
 * `FW_showRoom`, `FW_sortIndex`, `FW_roomIdx`; docs/03-architecture.md, 3.9).
 */
object StructureBuilder {

    /** Types without a control value; without an explicit group they go to the "System" section. */
    private val SYSTEM_TYPES = setOf(
        "FHEMWEB", "allowed", "telnet", "FileLog", "DbLog", "notify", "at", "watchdog", "Global",
        "eventTypes", "SVG", "weblink", "autocreate", "FHEM2FHEM", "MQTT2_SERVER", "DbRep", "logProxy",
        "HMinfo", "HMUARTLGW", "CUL", "HMLAN", "deCONZ", "HUEBridge", "SIGNALduino", "update",
    )

    /**
     * @param web the FHEMWEB instance the app talks to; its `hiddenroom`,
     *   `hiddengroup`, `sortRooms` and `roomIcons` apply.
     * @param showHidden show the devices of the room `hidden`, in all their
     *   rooms and in `hidden` itself. Otherwise such a device is left out
     *   everywhere, even if it is in other rooms as well.
     */
    fun build(devices: Collection<DeviceOutline>, web: DeviceOutline?, showHidden: Boolean = false): HomeStructure {
        val hiddenRooms = web?.attributes?.get("hiddenroom").splitList().toSet()
            .let { if (showHidden) it - RoomOutline.HIDDEN else it + RoomOutline.HIDDEN }
        val hiddenGroups = web?.attributes?.get("hiddengroup").splitList().toSet()
        val hiddenGroupPattern = web?.attributes?.get("hiddengroupRegexp")?.toAnchoredRegex()

        val byRoom = linkedMapOf<String, MutableList<DeviceOutline>>()
        for (device in devices) {
            if (!showHidden && RoomOutline.HIDDEN in device.rooms) continue
            val rooms = device.rooms.ifEmpty { listOf(RoomOutline.UNSORTED) }
            for (room in rooms) {
                if (room in hiddenRooms) continue
                byRoom.getOrPut(room) { mutableListOf() } += device
            }
        }

        val roomOrder = roomComparator(web?.attributes?.get("sortRooms"))
        val roomIcons = roomIconRules(web?.attributes?.get("roomIcons"))
        val rooms = byRoom.keys.sortedWith(roomOrder).map { room ->
            val members = byRoom.getValue(room)
            val charts = members.filter { it.type == "SVG" }.sortedWith(deviceOrder(room)).map { it.name }
            val system = members
                .filter { it.type in SYSTEM_TYPES && it.type != "SVG" && it.groups.isEmpty() }
                .sortedWith(deviceOrder(room))
                .map { it.name }
            val groups = sortedMapOf<String, MutableList<DeviceOutline>>()
            for (device in members) {
                if (device.type == "SVG" || device.name in system) continue
                for (group in device.groups.ifEmpty { listOf(device.type) }) {
                    if (group in hiddenGroups || hiddenGroupPattern?.matches(group) == true) continue
                    groups.getOrPut(group) { mutableListOf() } += device
                }
            }
            RoomOutline(
                name = room,
                groups = groups.map { (name, list) -> GroupOutline(name, list.sortedWith(deviceOrder(room)).map { it.name }) },
                charts = charts,
                system = system,
                icon = roomIcon(room, roomIcons),
            )
        }
        return HomeStructure(rooms)
    }

    /**
     * The FHEMWEB device the app is connected through (docs/02-fhem-interface.md,
     * 2.5): the one whose CSRF token matches, otherwise the one on the port of
     * the URL, otherwise the only one.
     *
     * @param configured name chosen by the user, e.g. behind a proxy without CSRF token.
     */
    fun findWebInstance(candidates: Collection<Device>, configured: String?, csrfToken: String?, port: Int?): Device? {
        val servers = candidates.filter { it.type == "FHEMWEB" && it.internals["PORT"] != null }
        return servers.firstOrNull { it.name == configured }
            ?: csrfToken?.let { token -> servers.firstOrNull { it.internals["CSRFTOKEN"] == token } }
            ?: port?.let { p -> servers.singleOrNull { it.internals["PORT"]?.substringAfterLast(':')?.toIntOrNull() == p } }
            ?: servers.singleOrNull()
    }

    /** `sortby` (Perl form ignored) › `alias_<room>` › `alias` › name, ignoring case. */
    fun sortKey(device: DeviceOutline, room: String?): String {
        device.sortBy?.takeUnless { it.startsWith("{") }?.let { return it.lowercase() }
        return device.displayName(room).lowercase()
    }

    private fun deviceOrder(room: String): Comparator<DeviceOutline> =
        compareBy<DeviceOutline> { sortKey(it, room) }.thenBy { it.name }

    /** `sortRooms`: regexes; listed rooms first in that order, the others alphabetically. */
    private fun roomComparator(sortRooms: String?): Comparator<String> {
        val patterns = sortRooms?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }
            ?.map { it.toAnchoredRegex() }
            .orEmpty()
        fun index(room: String): Int = patterns.indexOfFirst { it?.matches(room) == true }.let { if (it < 0) Int.MAX_VALUE else it }
        return compareBy<String> { index(it) }.thenBy { it }
    }

    /**
     * `roomIcons`: space separated `regex:icon` pairs. As in FHEMWEB the
     * pattern is matched as `^pattern$`, without grouping, and a pair without
     * icon removes the icon; an invalid pattern is skipped.
     */
    private fun roomIconRules(roomIcons: String?): List<Pair<Regex, String?>> =
        roomIcons?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }?.mapNotNull { rule ->
            val parts = rule.split(':')
            val pattern = try {
                Regex("^${parts[0]}$")
            } catch (e: IllegalArgumentException) {
                return@mapNotNull null
            }
            pattern to parts.getOrNull(1)?.takeIf { it.isNotEmpty() }
        }.orEmpty()

    /**
     * The icon FHEMWEB shows in front of [room] in its menu
     * (`FW_roomOverview`): `ico<room>`, unless a rule of `roomIcons` matches;
     * the last matching rule wins. `name@colour` carries a colour.
     */
    private fun roomIcon(room: String, rules: List<Pair<Regex, String?>>): StateIcon? {
        val rule = rules.lastOrNull { (pattern) -> pattern.containsMatchIn(room) }
        val icon = if (rule != null) rule.second else "ico$room"
        val parts = icon?.split('@') ?: return null
        val name = parts[0].takeIf(::isIconName) ?: return null
        return StateIcon(name, parts.getOrNull(1)?.takeIf { it.isNotEmpty() })
    }

    private fun String?.splitList(): List<String> =
        this?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

    private fun String.toAnchoredRegex(): Regex? = try {
        Regex("^(?:$this)$")
    } catch (e: IllegalArgumentException) {
        null
    }
}
