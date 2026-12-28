package de.ericz.worldclockv2.data

private const val MAX_LENGTH = 2048
private const val MAX_PORT = 65535

/** The scheme, the host and the port. */
private val address = Regex("(https?)://(\\[[^\\]]*\\]|[^:]*)(?::([0-9]+))?", RegexOption.IGNORE_CASE)
private val hostLabel = Regex("[a-zA-Z0-9]([a-zA-Z0-9-]*[a-zA-Z0-9])?")
private val ipv4Part = Regex("0|[1-9][0-9]{0,2}")
private val ipv6Group = Regex("[0-9a-fA-F]{1,4}")

/**
 * Whether [text] is the address of a weather server: `https://` with the name or the IP address of a host,
 * perhaps with a port, and nothing else. A name needs no dot, so `https://wttr:8002` in the network at home
 * will do.
 *
 * @param allowCleartext also takes `http://`, which a server stored by the Flutter app can have
 */
fun isServerAddress(text: String, allowCleartext: Boolean = false): Boolean {
    if (text.length > MAX_LENGTH) return false
    val (scheme, host, port) = address.matchEntire(text)?.destructured ?: return false
    if (!allowCleartext && scheme.length < "https".length) return false
    if (port.isNotEmpty() && !isPort(port.trimStart('0'))) return false
    return if (host.startsWith('[')) isIpv6(host.removeSurrounding("[", "]")) else isHost(host)
}

private fun isPort(digits: String) = digits.length in 1..5 && digits.toInt() <= MAX_PORT

private fun isHost(host: String): Boolean {
    val labels = host.split('.')
    if (labels.all { label -> label.all { it in '0'..'9' } }) return isIpv4(host)
    return labels.all(hostLabel::matches)
}

private fun isIpv4(text: String): Boolean {
    val parts = text.split('.')
    return parts.size == 4 && parts.all { ipv4Part.matches(it) && it.toInt() <= 255 }
}

/**
 * By hand, as `InetAddress` asks the name server on Android for what is no valid address. That it must not
 * do on the main thread, and the JVM of the tests does not do it.
 */
private fun isIpv6(text: String): Boolean {
    val sides = text.split("::")
    if (sides.size > 2) return false
    // The gap stands for one group of zeros at least.
    val hasGap = sides.size == 2
    val groups = sides.filter { it.isNotEmpty() }.flatMap { it.split(':') }
    // An IPv4 address can take the place of the last two.
    val endsInIpv4 = groups.isNotEmpty() && !text.endsWith(':') && isIpv4(groups.last())
    val hexGroups = if (endsInIpv4) groups.dropLast(1) else groups
    val size = hexGroups.size + (if (endsInIpv4) 2 else 0) + (if (hasGap) 1 else 0)
    return hexGroups.all(ipv6Group::matches) && if (hasGap) size <= 8 else size == 8
}
