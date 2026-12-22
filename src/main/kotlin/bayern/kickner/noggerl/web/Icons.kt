package bayern.kickner.noggerl.web

import kotlinx.html.FlowOrPhrasingContent
import kotlinx.html.HTMLTag
import kotlinx.html.TagConsumer
import kotlinx.html.visit

/** Symbols in `static/icons.svg` that are no suit. The id there is the name in lower case. */
enum class Icon {
    /** Three Noggerl, the logo. */
    LOGO,
    SEARCH,
    PLUS,
    MINUS,
    HEART,
    CLOCK,
    BACK,
    EDIT,
    TRASH,
    RESTORE,
    CAMERA,
    DOWN,
    UP,
    CLOSE,
    LOGOUT,
    IMPORT,
    COPY,
}

/** Shows [icon] in the text colour. Always decoration, the button or link around it has the label. */
fun FlowOrPhrasingContent.icon(icon: Icon) = symbol(icon.name.lowercase())

/** Shows the symbol [id] of `static/icons.svg`. */
internal fun FlowOrPhrasingContent.symbol(id: String) =
    SvgTag("svg", consumer, mapOf("class" to "icon", "aria-hidden" to "true")).visit {
        SvgTag("use", consumer, mapOf("href" to staticUrl("icons.svg") + "#$id")).visit {}
    }

/** A plain SVG element for kotlinx.html, which has no typed SVG children. */
private class SvgTag(tagName: String, consumer: TagConsumer<*>, attributes: Map<String, String>) :
    HTMLTag(tagName, consumer, attributes, inlineTag = true, emptyTag = false)
