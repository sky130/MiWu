package miwu.support.translate

fun interface TranslateHelper {

    fun translate(origin: String): String

    /** 规格的本地化字段可能缺失，也可能仍是英文，例如 output-1。 */
    fun translate(origin: String, localized: String): String =
        translate(localized.trim().takeUnless { it.isEmpty() || it.equals("null", true) } ?: origin.trim())

    /** 枚举依赖所属属性，例如 On 作为属性是开关，作为状态表示已开启。 */
    fun translateValue(property: String, origin: String, localized: String): String =
        translate(origin, localized)
}
