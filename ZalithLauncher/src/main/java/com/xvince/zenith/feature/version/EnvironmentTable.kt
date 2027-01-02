package com.xvince.zenith.feature.version

/** Environment variables stored as NAME=value lines */
object EnvironmentTable {
    private val NAME = Regex("[A-Za-z_][A-Za-z0-9_]*")

    fun isValidName(name: String) = NAME.matches(name)

    @JvmStatic
    fun parse(text: String): LinkedHashMap<String, String> {
        val table = LinkedHashMap<String, String>()
        text.lineSequence().forEach { line ->
            val split = line.indexOf('=')
            if (split > 0) {
                val name = line.substring(0, split).trim()
                if (isValidName(name)) table[name] = line.substring(split + 1)
            }
        }
        return table
    }

    fun format(table: Map<String, String>) = table.entries.joinToString("\n") { "${it.key}=${it.value}" }
}
