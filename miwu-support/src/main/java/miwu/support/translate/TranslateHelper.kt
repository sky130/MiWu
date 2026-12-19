package miwu.support.translate

fun interface TranslateHelper {

    fun translate(origin: String): String

    /** 规格的本地化字段可能缺失，也可能仍是英文，例如 output-1。 */
    fun translate(origin: String, localized: String): String =
        translate(localized.ifBlank { origin }.trim())
}
