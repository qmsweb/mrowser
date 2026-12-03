package com.ipvio.stream

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/*
 * Round 17b – "Cinematic Remake" of the home screen (design "IPVIO Cinematic Remake", picture 1):
 *  - The whole screen shows the scene image of the selected title (soft crossfade, slow zoom).
 *  - Top left are title, ratings, year, genre, length and description of this title (billboard).
 *  - The selected row stays in the lower half (PivotSpec), rows above disappear.
 *  - In the selected row the other cards step back (darkened), the selected one grows.
 */

/** Last selected movie/series (set by the cards); the home screen shows it in the background. */
object Billboard {
    var focused by mutableStateOf<Item?>(null)
    /** true while the focus is on a title card (not in the big picture, on the tiles or in the sidebar). */
    var cardFocus by mutableStateOf(false)
    /** Position of the selected card (to compute the top edge of its row, see hiding in HomeScreen). */
    var focusCo: LayoutCoordinates? = null
    /** true while the background with the info at the top is really shown (then the big picture pauses). */
    var active by mutableStateOf(false)
    /** T-107: counts key presses on the home screen; the calm trailer waits for this to stay still. */
    var keyTick by mutableStateOf(0)
    /** T-107: true while everything but the two trailer buttons is faded out. */
    var calm by mutableStateOf(false)
    /** T-107: selected button while calm ([BillboardLogic.CALM_PLAY] / [BillboardLogic.CALM_STOP]). */
    var calmSel by mutableStateOf(BillboardLogic.CALM_PLAY)
    /** T-107: the user stopped the trailer of the title in [focused]; the next title plays again. */
    var trailerStopped by mutableStateOf(false)
    fun mark(item: Item) {
        // T-104: live channels too (channel info and a muted preview in the big picture); not in the classic home (T-106)
        if (item.kind == Kind.LIVE && !BillboardLogic.liveInPreview(General.homeClassic)) return
        cardFocus = true
        if (focused?.id != item.id) { focused = item; trailerStopped = false }
    }
}

/** Like onFocusChanged for title cards: reports the focus, marks the title for the background and remembers the card's position. */
fun Modifier.billboardFocus(item: Item, onFocus: (Boolean) -> Unit): Modifier = composed {
    val holder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    this.onGloballyPositioned { holder[0] = it }.onFocusChanged { s ->
        onFocus(s.isFocused)
        if (s.isFocused) { Billboard.mark(item); Billboard.focusCo = holder[0] }
    }
}

/** true while the row containing a card has the focus (the other cards are darkened). */
val LocalRowFocus = compositionLocalOf { false }

/**
 * Keeps the selected element of a list at a fixed height ([pivot] = fraction of the height where the top edge sits).
 * Very large elements (the big picture at the top) are only brought into view as far as necessary, as before.
 */
@OptIn(ExperimentalFoundationApi::class)
class PivotSpec(private val pivot: Float, private val list: () -> androidx.compose.foundation.lazy.LazyListState) : BringIntoViewSpec {
    @Suppress("OVERRIDE_DEPRECATION")
    override val scrollAnimationSpec = tween<Float>(ThemeMath.pivotScrollMs(Look.motion), easing = FastOutSlowInEasing)
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        if (size >= containerSize * 0.45f) return SmoothSpec.calculateScrollDistance(offset, size, containerSize)
        val d = offset - containerSize * pivot
        // 17c: At the start/end of the list it cannot go further – then ask for nothing more (otherwise the list keeps trying endlessly,
        // which keeps the Fire TV busy permanently). Ignore small remainders.
        val st = list()
        if (d < 0f && !st.canScrollBackward) return 0f
        if (d > 0f && !st.canScrollForward) return 0f
        return if (kotlin.math.abs(d) < 2f) 0f else d
    }
}

/** Full-screen background with the scene image of the title; without an image a gradient from the title color. */
@Composable
fun BillboardBackdrop(item: Item?, modifier: Modifier = Modifier, dim: Float = 0f, trailerOn: Boolean = false, liveOn: Boolean = false, calmFade: () -> Float = { 0f }, cinema: Boolean = false) {
    // While a trailer plays under the page (TrailerPreview), the background leaves a hole and the picture steps aside
    val hole = trailerOn && TrailerHole.rect != null
    Box(modifier.holeBackground(Bg)) {
        // 17c: calm picture (no constant zoom), medium image size (w780) instead of full resolution – saves memory and computing time
        Crossfade(item, animationSpec = tween(if (Look.motion == 0) 0 else 600), label = "bb") { it0 ->
            if (it0 != null && it0.kind == Kind.LIVE) {
                // T-104: a live channel: its logo where the video will be, the muted preview on top once it plays
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.align(Alignment.TopEnd).fillMaxWidth(0.72f).aspectRatio(16f / 9f).background(Color(0xFF0B0B10))) {
                        // T-105: the last picture seen of the channel until the preview plays; without one the logo
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        val still = remember(it0.id, LiveStills.version) { LiveStills.model(ctx, it0) }
                        if (still != null) AsyncImage(still, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else it0.logo?.let { l -> AsyncImage(l, null, Modifier.align(Alignment.Center).fillMaxWidth(0.34f).aspectRatio(16f / 9f), contentScale = ContentScale.Fit) }
                        LivePreview(it0, liveOn, Modifier.fillMaxSize())
                    }
                }
            } else if (it0 != null) {
                val m = rememberMeta(it0)
                // Full-screen picture: the poster fallback keeps the card size w342 also with "Weak device" (T-070)
                // T-103: without TMDB pictures the provider's cover (before: a dark placeholder, e.g. titles TMDB does not know)
                // T-107 cinema view: the full picture size, the whole screen
                val url = m?.backdrop?.let { b -> if (cinema) b else cardBackdrop(b) } ?: m?.poster?.let { p -> DevicePerfLogic.cardPoster(p, false) }
                    ?: it0.logo?.takeIf { it0.kind != Kind.LIVE && it.isNotBlank() }
                if (url != null) AsyncImage(url, null, Modifier.fillMaxSize().graphicsLayer { alpha = if (hole) 0f else 1f }, contentScale = ContentScale.Crop, alignment = if (cinema) Alignment.Center else Alignment.TopEnd)
                else ArtPlaceholder(it0, Modifier.fillMaxSize(), showTitle = false)
            }
        }
        // Home screen option: the selected title's trailer after 2 s behind the picture (not for live channels)
        if (trailerOn && item != null && item.kind != Kind.LIVE) {
            val m = rememberFullMeta(item, rememberMeta(item))
            TrailerPreview(m?.trailerKey, active = true, trailerLang = m?.trailerLang,
                // T-107: the trailer uses the whole screen, centred and not cut (largest 16:9 picture that fits)
                modifier = Modifier.align(Alignment.Center).fillMaxSize().aspectRatio(16f / 9f))
        }
        // Gradients: strong on the left (text), at the bottom into the background (rows), subtle at the top
        // T-107: the calm trailer fades the gradients out too, so the video is seen as it is
        if (cinema) {
            // Cinema view: the cover fills the screen; only a soft shade at the left (title) and at the bottom (rows)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - calmFade() }.background(Brush.horizontalGradient(0f to Bg.copy(alpha = .8f), 0.3f to Bg.copy(alpha = .45f), 0.6f to Color.Transparent)))
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - calmFade() }.background(Brush.verticalGradient(0f to Bg.copy(alpha = .45f), 0.2f to Color.Transparent, 0.45f to Color.Transparent, 0.62f to Bg.copy(alpha = .6f), 1f to Bg.copy(alpha = .85f))))
        } else {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - calmFade() }.background(Brush.horizontalGradient(0f to Bg, 0.24f to Bg.copy(alpha = .94f), 0.48f to Bg.copy(alpha = .5f), 0.72f to Color.Transparent)))
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - calmFade() }.background(Brush.verticalGradient(0f to Bg.copy(alpha = .5f), 0.16f to Color.Transparent, 0.38f to Color.Transparent, 0.58f to Bg.copy(alpha = .82f), 0.78f to Bg)))
        }
        // Optional extra darkening (search): white text stays readable on bright scene images
        if (dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
    }
}

/** Info about the selected title at the top left (like the big picture, but for every selected title). */
@Composable
fun BillboardInfo(item: Item, modifier: Modifier = Modifier) {
    Crossfade(item, animationSpec = tween(if (Look.motion == 0) 0 else 450), label = "bbi", modifier = modifier) { c ->
        if (c.kind == Kind.LIVE) { LiveBillboardInfo(c); return@Crossfade }
        val m = rememberFullMeta(c, rememberMeta(c))
        Column(Modifier.widthIn(max = dpx(980)), verticalArrangement = Arrangement.spacedBy(dpx(14))) {
            // Only the picture quality: the filter above already says movie or series
            qualityOf(c)?.let { Kicker(it.uppercase()) }
            // The info block must fit into the space above the selected row: title always single-line (long titles smaller),
            // description at most two lines. Otherwise it runs into the row title.
            // T-103: smaller than before (84 / 66 / 54), like the maintainer's reference picture; same font as the rest of the app
            val classic = General.homeClassic   // T-106
            val tsz = BillboardLogic.titleSp(c.title.length, classic)
            Text(
                raw = true, text = c.title, color = Tok.TextHi, fontSize = spx(tsz), lineHeight = spx(BillboardLogic.titleLineSp(tsz, classic)),
                fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            HeroMetaLine(c, m, dots = false)
            m?.overview?.takeIf { it.isNotBlank() }?.let {
                // T-103: three lines (the smaller title leaves room for one more)
                Text(raw = true, text = TitleText.short(it, BillboardLogic.descChars(classic)), color = Tok.TextMid, fontSize = spx(20), lineHeight = spx(29), maxLines = BillboardLogic.descLines(classic), overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * T-104: info of a live channel in the big preview: LIVE, channel name, the show running now with its time and progress,
 * the beginning of its description, and the next show. Without guide data only LIVE and the channel name.
 */
@Composable
private fun LiveBillboardInfo(c: Item) {
    val epg by produceState(emptyList<EpgEntry>(), c.id) { value = runCatching { Epg.now(c) }.getOrDefault(emptyList()) }
    val nowE = Epg.current(epg)
    val next = nowE?.let { n -> epg.firstOrNull { it.start >= n.end } }
    Column(Modifier.widthIn(max = dpx(980)), verticalArrangement = Arrangement.spacedBy(dpx(14))) {
        Kicker("LIVE" + (qualityOf(c)?.let { "  ·  " + it.uppercase() } ?: ""))
        val tsz = BillboardLogic.titleSp(c.title.length)
        Text(
            raw = true, text = c.title, color = Tok.TextHi, fontSize = spx(tsz), lineHeight = spx(BillboardLogic.titleLineSp(tsz)),
            fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (nowE != null) {
            Text(raw = true, text = nowE.title, color = Tok.TextHi, fontSize = spx(24), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dpx(14))) {
                Text(raw = true, text = hhmm(nowE.start) + " – " + hhmm(nowE.end), color = Tok.TextMid, fontSize = spx(17), maxLines = 1)
                val frac = BillboardLogic.progress(System.currentTimeMillis() / 1000, nowE.start, nowE.end)
                Box(Modifier.width(dpx(220)).height(dpx(4)).clip(RoundedCornerShape(50)).background(Color(0x33FFFFFF))) {
                    Box(Modifier.fillMaxWidth(frac).height(dpx(4)).background(Accent1))
                }
            }
            nowE.desc.takeIf { it.isNotBlank() }?.let {
                Text(raw = true, text = TitleText.short(it, BillboardLogic.DESC_CHARS), color = Tok.TextMid, fontSize = spx(20), lineHeight = spx(29), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            next?.let { n ->
                Text(raw = true, text = Lang.tr("Danach") + ": " + hhmm(n.start) + "  " + n.title, color = Tok.TextLow, fontSize = spx(16), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Small overline with a glowing bar (kind, New, quality). */
@Composable
fun Kicker(text: String, raw: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dpx(12))) {
        Box(
            Modifier.width(dpx(5)).height(dpx(24)).shadow(dpx(10), RoundedCornerShape(50), ambientColor = Accent1, spotColor = Accent1)
                .clip(RoundedCornerShape(50)).background(Accent1)
        )
        Text(raw = raw, text = text, color = Accent2, fontSize = spx(17), fontWeight = FontWeight.SemiBold, letterSpacing = 3.sp, maxLines = 1)
    }
}

