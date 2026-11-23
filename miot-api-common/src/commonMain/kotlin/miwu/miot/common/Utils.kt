package miwu.miot.common

fun getRandomDeviceId() = (1..16)
    .map { RANDOM_TEMP_CHARS.random() }
    .joinToString("")

fun getNonce() = (1..16)
    .map { LONG_TEMP_CHARS.random() }
    .joinToString("")

/**
 * Extracts the JSON object from the response returned by Xiaomi Passport.
 *
 * The endpoint normally prefixes the payload with `&&&START&&&`, but that
 * marker has changed between Passport deployments and some responses contain
 * a trailing callback marker. Looking for the JSON boundaries keeps the
 * parser compatible with both forms while still rejecting an empty response.
 */
fun String.removePrefix(): String {
    val start = indexOf('{')
    val end = lastIndexOf('}')
    require(start >= 0 && end >= start) { "Invalid Xiaomi Passport response" }
    return substring(start, end + 1)
}
