package bayern.kickner.noggerl.web

import bayern.kickner.noggerl.BuildConfig
import bayern.kickner.noggerl.Services
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respondText
import kotlinx.html.ButtonType
import kotlinx.html.FlowContent
import kotlinx.html.FormMethod
import kotlinx.html.InputType
import kotlinx.html.MAIN
import kotlinx.html.a
import kotlinx.html.body
import kotlinx.html.button
import kotlinx.html.footer
import kotlinx.html.form
import kotlinx.html.h1
import kotlinx.html.head
import kotlinx.html.header
import kotlinx.html.html
import kotlinx.html.input
import kotlinx.html.link
import kotlinx.html.main
import kotlinx.html.meta
import kotlinx.html.script
import kotlinx.html.section
import kotlinx.html.span
import kotlinx.html.stream.createHTML
import kotlinx.html.title

/** Everything below this path is public and comes from the resources. */
const val STATIC_PATH: String = "/static/"

/**
 * Address of a static file with the build time as query. Static files are cached for an hour, a new build gives them a
 * new address, so browsers load the new stylesheet and script right after an update.
 */
internal fun staticUrl(file: String): String = "$STATIC_PATH$file?v=${BuildConfig.BUILD_TIME}"

/**
 * Answers with a page in the common frame.
 *
 * Rendered without pretty printing, which would add white space inside text areas and between inline elements.
 *
 * @param page Class of the body, the stylesheet uses it for what only exists on one page.
 */
suspend fun ApplicationCall.respondPage(services: Services, page: String, title: String, status: HttpStatusCode = HttpStatusCode.OK, content: MAIN.() -> Unit) {
    val texts = services.texts
    val user = userOrNull
    val editor = user != null && services.canEdit(user)
    val markup = createHTML(prettyPrint = false).html {
        attributes["lang"] = texts.htmlLang
        head {
            meta(charset = "utf-8")
            meta(name = "viewport", content = "width=device-width, initial-scale=1, viewport-fit=cover")
            meta(name = "color-scheme", content = "dark")
            meta(name = "theme-color", content = "#17593c")
            title("$title · Noggerl")
            link(rel = "icon", href = staticUrl("favicon.svg")) { attributes["type"] = "image/svg+xml" }
            // Makes Noggerl installable on a phone. There is no service worker, it always needs the server
            link(rel = "manifest", href = staticUrl("manifest.json"))
            link(rel = "apple-touch-icon", href = staticUrl("icons/app-180.png"))
            link(rel = "stylesheet", href = staticUrl("noggerl.css"))
            script(src = staticUrl("noggerl.js")) { attributes["defer"] = "defer" }
        }
        body(page) {
            header("top wrap") {
                a("/", classes = "brand") {
                    icon(Icon.LOGO)
                    span { +"Noggerl" }
                }
                // The title also names the buttons on a phone, where only the icons are left
                if (editor) a("/import", classes = "btn dark") {
                    attributes["title"] = texts.importRecipes
                    icon(Icon.IMPORT)
                    span { +texts.importRecipes }
                }
                if (editor) a("/new", classes = "btn new") {
                    attributes["title"] = texts.newRecipe
                    icon(Icon.PLUS)
                    span { +texts.newRecipe }
                }
            }
            main { content() }
            if (user != null) footer("foot wrap") {
                // Without a name from the provider the id takes its place, and nobody wants to be greeted with that
                span { +texts.greeting(user.name.takeIf { it != user.sub }, canEdit = editor) }
                if (editor) a("/trash", classes = "quiet") {
                    icon(Icon.TRASH)
                    +texts.trash
                }
                postButton("/auth/logout", texts.signOut, "quiet", Icon.LOGOUT)
            }
        }
    }
    respondText("<!DOCTYPE html>\n$markup", ContentType.Text.Html, status)
}

/** Answers with a page that only says [text]. It never redirects on its own. */
suspend fun ApplicationCall.respondMessage(services: Services, status: HttpStatusCode, text: String, signInButton: Boolean = false) =
    respondPage(services, "message", text, status) {
        section("paper wrap") {
            h1 { +text }
            if (signInButton) a("/auth/login", classes = "btn") { +services.texts.signIn }
            else a("/", classes = "btn") { +services.texts.backToAll }
        }
    }

/** A button that sends an empty `POST` to [path]. [fields] are sent along as hidden fields. */
fun FlowContent.postButton(path: String, label: String, classes: String, icon: Icon, fields: Map<String, String> = emptyMap(), showLabel: Boolean = true) =
    form(action = path, method = FormMethod.post, classes = "inline") {
        fields.forEach { (name, value) -> input(InputType.hidden, name = name) { this.value = value } }
        button(type = ButtonType.submit, classes = classes) {
            attributes["title"] = label
            icon(icon)
            span(if (showLabel) null else "hidden") { +label }
        }
    }
