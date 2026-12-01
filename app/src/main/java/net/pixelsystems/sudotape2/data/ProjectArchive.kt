package net.pixelsystems.sudotape2.data

/**
 * [name] made safe as a file and folder name in a project's archive ([ProjectRepository.writeArchive]), on any
 * system it may land on: characters Windows refuses in a name, or that would make a path, become "_"; dots and
 * spaces at either end go (Windows drops them, and a leading dot hides a file elsewhere); a name Windows keeps for a
 * device ("CON", "COM1") gets a "_" after it; a name left blank becomes "SudoTape project". Otherwise it is the
 * project's own name, so the archive reads as it. Names are at most 50 characters, so length is no concern.
 */
fun archiveName(name: String): String {
    val safe = name.map { if (it in REFUSED || it.isISOControl()) '_' else it }
        .joinToString("")
        .trim { it == '.' || it.isWhitespace() }
        .ifBlank { "SudoTape project" }
    return if (safe.uppercase() in RESERVED) "${safe}_" else safe
}

/** The names Windows keeps for devices, refused as file names even with an extension after them. */
private val RESERVED = setOf("CON", "PRN", "AUX", "NUL") + (1..9).flatMap { listOf("COM$it", "LPT$it") }

/** What Windows refuses in a file name; the slash would also make a folder. */
private const val REFUSED = "/\\:*?\"<>|"
