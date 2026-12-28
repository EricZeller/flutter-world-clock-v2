package de.ericz.worldclockv2.data

/** The wttr.in server that the user can choose. */
object WttrServer {
    /**
     * Whether [url] can be set as the server. Only encrypted servers: up to
     * version 1.14 `http://` was possible too, so one can still be stored.
     */
    fun isValidUrl(url: String): Boolean = isServerAddress(url)
}
