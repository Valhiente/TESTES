package br.com.atlaz.auto

/** Pure, read-only OBD-II mode 01 parser. All values are nullable if unsupported. */
object ObdParser {
    private fun bytes(raw: String, pid: String): List<Int>? {
        val normalized = raw.uppercase().replace("\\s+".toRegex(), "")
            .replace(">", "").replace("\\r", "").replace("\\n", "")
        val index = normalized.indexOf("41$pid")
        if (index < 0) return null
        val payload = normalized.substring(index + 4)
        return payload.chunked(2).filter { it.length == 2 }.mapNotNull { it.toIntOrNull(16) }
    }
    fun rpm(raw: String): Double? = bytes(raw, "0C")?.takeIf { it.size >= 2 }?.let { (it[0] * 256 + it[1]) / 4.0 }
    fun speedKmh(raw: String): Int? = bytes(raw, "0D")?.firstOrNull()
    fun coolantC(raw: String): Int? = bytes(raw, "05")?.firstOrNull()?.minus(40)
    fun mapKpa(raw: String): Int? = bytes(raw, "0B")?.firstOrNull()
}
