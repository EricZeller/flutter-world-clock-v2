package de.ericz.worldclockv2.data

/** The wttr.in server that the user can choose. */
object WttrServer {
    private val url = Regex("https://([a-zA-Z0-9-]+[.])+[a-zA-Z0-9-]+(:[0-9]{1,5})?")

    /**
     * Whether [url] can be set as the server, also with a port. Only encrypted
     * servers: up to version 1.14 `http://` was possible too, so one can still
     * be stored.
     */
    fun isValidUrl(url: String): Boolean = this.url.matches(url)
}
