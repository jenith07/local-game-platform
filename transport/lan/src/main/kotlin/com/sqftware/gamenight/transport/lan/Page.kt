package com.sqftware.gamenight.transport.lan

import com.sqftware.gamenight.platform.Connection
import com.sqftware.gamenight.platform.PROTOCOL
import com.sqftware.gamenight.platform.TABLE_WIRE
import com.sqftware.gamenight.table.Deck
import com.sqftware.gamenight.table.Print
import com.sqftware.gamenight.table.Property
import com.sqftware.gamenight.transport.socket.hostOverSocket
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.encodeURLParameter
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.header
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondRedirect
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

private val FILES = mapOf(
    "index.html" to ContentType.Text.Html,
    "style.css" to ContentType.Text.CSS,
    "main.js" to ContentType.Text.JavaScript,
    "line.js" to ContentType.Text.JavaScript,
    "launch.js" to ContentType.Text.JavaScript,
    "seal.js" to ContentType.Text.JavaScript,
    "sjcl.js" to ContentType.Text.JavaScript,
    "offer.js" to ContentType.Text.JavaScript,
    "chain.js" to ContentType.Text.JavaScript,
    "dom.js" to ContentType.Text.JavaScript,
    "drag.js" to ContentType.Text.JavaScript,
    "draw.js" to ContentType.Text.JavaScript,
    "fly.js" to ContentType.Text.JavaScript,
    "pegs.js" to ContentType.Text.JavaScript,
    "pieces.js" to ContentType.Text.JavaScript,
    "roll.js" to ContentType.Text.JavaScript,
    "slant.js" to ContentType.Text.JavaScript,
    "sound.js" to ContentType.Text.JavaScript,
    "table.js" to ContentType.Text.JavaScript,
)

private val RECORDINGS = listOf("dice", "chips").flatMap { name -> (1..6).map { "${name}_$it.ogg" } } + (1..4).map { "tile_$it.ogg" } +
    listOf("checker", "flap", "pigs", "taken", "turned", "dropped").flatMap { name -> (1..3).map { "${name}_$it.ogg" } } + listOf("coin_1.ogg", "knock_1.ogg", "bust_1.ogg", "cheer_1.ogg", "game_over.ogg")

/**
 * What the browsers at a table are given: the [pictures] on cards and of games, as SVG, and the Android app they could have instead, its
 * [appId] and the [scheme] of links to it.
 */
class Browsers(val pictures: String, val appId: String, val scheme: String)

/** As [hostOverSocket]. Where it takes [browsers], they are served a page to play on. */
suspend fun <T> hostOverLan(serve: suspend (Connection) -> Unit, port: Int, browsers: Browsers? = null, whileOpen: suspend (port: Int) -> T): T =
    hostOverSocket(serve, port, alongside = { browsers?.let { page(it) } }, whileOpen = whileOpen)

/** The page a browser plays on, as a guest like any other. It is told what to speak by the host it got the page from. */
fun Route.page(browsers: Browsers) {
    fun answer(path: String, respond: suspend ApplicationCall.() -> Unit) = get(path) {
        // Another host, with another version of the page, may have this address tomorrow
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respond()
    }

    fun serve(path: String, type: ContentType, text: ApplicationCall.() -> String) = answer(path) { respondText(text(), type) }

    // Zipped, as it may go up a home's slow line, and stays in memory until whoever asked has read it: over the internet, anyone can ask
    fun send(path: String, type: ContentType, read: () -> ByteArray) {
        val zipped by lazy { read().zipped() }

        answer(path) {
            response.header(HttpHeaders.ContentEncoding, "gzip")
            respondBytes(zipped, type)
        }
    }

    fun send(file: String, type: ContentType) = send(if (file == "index.html") "/" else "/$file", type) { resource("browser/$file").readBytes() }

    FILES.forEach { (file, type) -> send(file, type) }
    RECORDINGS.forEach { send(it, ContentType.Audio.OGG) }
    (listOf("blocks", "headshots", "pigs") + Print.sheets.keys.map { it.name.lowercase() }).forEach { send("$it.webp", ContentType.Image.WEBP) }
    send("jost.ttf", ContentType.Font.Ttf)
    send("/pictures.svg", ContentType.Image.SVG) { browsers.pictures.toByteArray() }
    serve("/versions.js", ContentType.Text.JavaScript) { "export const versions = { protocol: $PROTOCOL, wire: $TABLE_WIRE };\n" }
    send("/deeds.js", ContentType.Text.JavaScript) { deeds.toByteArray() }
    serve("/prints.js", ContentType.Text.JavaScript) { prints }
    serve("/app.js", ContentType.Text.JavaScript) {
        """
        export const appLink = '${linkToApp(browsers).orEmpty()}';
        export const inviteIntent = '${if (isAndroid) intentTo(browsers) else ""}';
        export const opensAppsUnasked = $opensAppsUnasked;
        """.trimIndent()
    }

    answer(JOIN) { respondRedirect(linkToApp(browsers)?.takeIf { opensAppsUnasked } ?: "/") }
}

/** What each picture on a card is called, in the order they are on their deck's sheet, and the decks with nothing in the corners of their cards. */
private val prints = """
    export const PRINTS = { ${Print.sheets.entries.joinToString { (deck, prints) -> "$deck: { ${prints.joinToString { "$it: '${it.word}'" }} }" }} };
    export const ALL_FACE = [${Deck.entries.filter { it.isAllFace }.joinToString { "'$it'" }}];
""".trimIndent()

/** Every property, in the order a hand is sorted by, and what is on its deed. */
private val deeds get() = Property.entries.joinToString("\n", "export const DEEDS = {\n", "\n};\n") { property ->
    val raises = property.raises.joinToString { (what, charge) -> "['$what', '$charge']" }
    val terms = property.terms.joinToString { "'$it'" }

    "    ${property.name}: { title: '${property.title}', heading: '${property.heading}', group: '${property.group}', picture: '${property.picture.orEmpty()}', rent: '${property.rent}', raises: [$raises], terms: [$terms] },"
}

/** Opens the app at this table, on an Android phone that has it, and the page on one that does not. */
private fun ApplicationCall.linkToApp(browsers: Browsers): String? {
    val here = request.headers[HttpHeaders.Host]?.let(LanAddress::read)?.takeIf { isAndroid } ?: return null

    return "intent://${here.typed}#${intentTo(browsers)};S.browser_fallback_url=${here.page.encodeURLParameter()};end"
}

private fun intentTo(browsers: Browsers) = "Intent;scheme=${browsers.scheme};package=${browsers.appId}"

// Chrome and those built on it. A page another app shows inside itself says it is Chrome too, and fails at such a link.
private val ApplicationCall.opensAppsUnasked get() = "Chrome/" in userAgent && "; wv)" !in userAgent

private val ApplicationCall.isAndroid get() = "Android" in userAgent

private val ApplicationCall.userAgent get() = request.headers[HttpHeaders.UserAgent].orEmpty()

private fun ByteArray.zipped() = ByteArrayOutputStream().also { zipped -> GZIPOutputStream(zipped).use { it.write(this) } }.toByteArray()

// By its whole path, since a minified app has renamed the packages that a path from a class would start at
private fun resource(path: String) = checkNotNull(Browsers::class.java.classLoader?.getResource(path)) { "$path is not in the app" }
