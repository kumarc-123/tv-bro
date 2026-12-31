package com.phlox.tvwebbrowser.home

import android.graphics.BitmapFactory
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phlox.tvwebbrowser.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Date

/** Gives the icon of the site of a page, null if it has none */
typealias LogoLoader = suspend (url: String) -> ImageBitmap?

/** What the user does on the home screen */
interface HomeActions {
    fun search()
    fun voiceSearch()
    fun open(url: String)
    fun carryOn(video: WatchedVideo)
    /** Carry on is not wanted: the video leaves the list */
    fun forget(video: WatchedVideo)
    fun addSite()
    fun editSite(site: HomeSite)
    /** The site of the page [url] goes to a number key */
    fun addSiteOf(url: String)
    fun bookmarks()
    fun history()
}

/** What has the focus of the remote; it comes back there when the screen gets the focus again */
enum class HomeFocus {
    KEY_0, KEY_1, KEY_2, KEY_3, KEY_4, KEY_5, KEY_6, KEY_7, KEY_8, KEY_9,
    SEARCH, VOICE, VIDEO, NEXT_VIDEO, BOOKMARKS, HISTORY;

    companion object {
        fun ofDigit(digit: Int) = entries[digit]
    }
}

/** Not a data class: two requests of the same item are two */
class HomeFocusRequest(val item: HomeFocus)

/** The colors of an item: the focused one is always a marigold plate with dark ink */
private class ItemColors(val plate: Color, val ink: Color, val focused: Boolean)

/**
 * The home screen of the TV interface: the sites on the keys of a remote (its number keys open them), and the
 * videos to carry on with.
 *
 * @param focusRequest gives the focus to its item, each new one again
 */
@Composable
fun HomeScreen(
    state: HomeState, actions: HomeActions, focusRequest: HomeFocusRequest?, loadLogo: LogoLoader,
    onFocused: (HomeFocus) -> Unit
) {
    if (state.opening != null) {
        Opening(state.opening)
        return
    }
    val requesters = remember { HomeFocus.entries.associateWith { FocusRequester() } }
    LaunchedEffect(focusRequest) {
        val item = focusRequest?.item ?: return@LaunchedEffect
        requesters.getValue(if (canFocus(item, state)) item else firstFocus(state)).requestFocus()
    }
    val focusable: (HomeFocus) -> Modifier = { item ->
        Modifier.focusRequester(requesters.getValue(item)).onFocusChanged { if (it.isFocused) onFocused(item) }
    }
    Row(
        Modifier.fillMaxSize().background(HomeColors.Ground).padding(horizontal = 48.dp, vertical = 30.dp),
        horizontalArrangement = Arrangement.spacedBy(42.dp)
    ) {
        Column(Modifier.weight(370f).fillMaxHeight()) {
            Header()
            Spacer(Modifier.height(16.dp))
            SearchField(state.voiceSearch, actions, focusable)
            Spacer(Modifier.height(26.dp))
            Videos(state.videos, actions, focusable)
        }
        Keypad(state, actions, loadLogo, focusable, Modifier.weight(452f).fillMaxHeight())
    }
}

internal fun canFocus(item: HomeFocus, state: HomeState): Boolean = when (item) {
    HomeFocus.SEARCH, HomeFocus.BOOKMARKS, HomeFocus.HISTORY -> true
    HomeFocus.VOICE -> state.voiceSearch
    HomeFocus.VIDEO -> state.videos.isNotEmpty()
    HomeFocus.NEXT_VIDEO -> state.videos.size > 1
    else -> state.key(item.ordinal) != null
}

internal fun firstFocus(state: HomeState): HomeFocus =
    if (canFocus(HomeFocus.KEY_1, state)) HomeFocus.KEY_1 else HomeFocus.SEARCH

/** A page is on its way: the screen waits for it with its name, so it is clear what happens */
@Composable
private fun Opening(site: String) {
    Box(Modifier.fillMaxSize().background(HomeColors.Ground), Alignment.Center) {
        Label(stringResource(R.string.home_opening, site), HomeType.Title, HomeColors.Muted)
    }
}

@Composable
private fun Header() {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Label(stringResource(R.string.home_brand), HomeType.Brand, HomeColors.Text)
        Label(clock(), HomeType.Clock, HomeColors.Muted)
    }
}

/** The time as the device shows it, on the minute */
@Composable
private fun clock(): String {
    val context = LocalContext.current
    val format = remember(context) { DateFormat.getTimeFormat(context) }
    val text by produceState(format.format(Date()), format) {
        while (true) {
            value = format.format(Date())
            delay(DateUtils.MINUTE_IN_MILLIS - System.currentTimeMillis() % DateUtils.MINUTE_IN_MILLIS)
        }
    }
    return text
}

@Composable
private fun SearchField(voiceSearch: Boolean, actions: HomeActions, focusable: (HomeFocus) -> Modifier) {
    Row(Modifier.fillMaxWidth().height(56.dp), Arrangement.spacedBy(10.dp)) {
        Item(focusable(HomeFocus.SEARCH).weight(1f).fillMaxHeight(), RoundedCornerShape(28.dp), HomeColors.Text,
            HomeColors.Ink, onClick = actions::search) { colors ->
            Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icon(R.drawable.ic_search, colors.ink, 24)
                Label(stringResource(R.string.home_search), HomeType.Body, colors.ink)
            }
        }
        if (voiceSearch) {
            val description = stringResource(R.string.voice_search)
            Item(focusable(HomeFocus.VOICE).size(56.dp).semantics { contentDescription = description },
                RoundedCornerShape(28.dp), HomeColors.Raised, HomeColors.Text, onClick = actions::voiceSearch) { colors ->
                Icon(R.drawable.ic_voice_search, colors.ink, 24, Modifier.align(Alignment.Center))
            }
        }
    }
}

/** The video watched last, big, and the one before it; what goes here when there is none */
@Composable
private fun ColumnScope.Videos(videos: List<HomeVideo>, actions: HomeActions, focusable: (HomeFocus) -> Modifier) {
    val first = videos.firstOrNull()
    if (first == null) {
        Label(stringResource(R.string.home_no_videos), HomeType.Caption, HomeColors.Muted, maxLines = 3)
        return
    }
    val forget = stringResource(R.string.remove_from_list)
    VideoItem(focusable(HomeFocus.VIDEO).weight(1f, fill = false), forget, { actions.forget(first.video) },
        { actions.carryOn(first.video) }) { colors ->
        Column {
            Box(Modifier.weight(1f, fill = false).aspectRatio(16f / 9f, matchHeightConstraintsFirst = false)
                .clip(RoundedCornerShape(12.dp))) {
                Picture(first, HomeType.Brand)
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(6.dp).background(HomeColors.Ink)) {
                    //on the marigold plate it would be lost
                    Box(Modifier.fillMaxWidth(first.video.progress).fillMaxHeight()
                        .background(if (colors.focused) HomeColors.Text else HomeColors.Focus))
                }
            }
            Spacer(Modifier.height(8.dp))
            Label(first.video.title.ifBlank { first.site }, HomeType.Title, colors.ink)
            Label(stringResource(R.string.home_carry_on_site, timeOf(first.video), first.site), HomeType.Caption,
                if (colors.focused) colors.ink else HomeColors.Muted)
        }
    }
    val second = videos.getOrNull(1) ?: return
    Spacer(Modifier.height(PLATE_OUTSET * 2 + 2.dp))
    VideoItem(focusable(HomeFocus.NEXT_VIDEO).fillMaxWidth(), forget, { actions.forget(second.video) },
        { actions.carryOn(second.video) }) { colors ->
        Row(Modifier, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(width = 96.dp, height = 54.dp).clip(RoundedCornerShape(8.dp))) { Picture(second, HomeType.Body) }
            Column(Modifier.weight(1f)) {
                Label(second.video.title.ifBlank { second.site }, HomeType.Body, colors.ink)
                Label(stringResource(R.string.home_carry_on, timeOf(second.video)), HomeType.Caption,
                    if (colors.focused) colors.ink else HomeColors.Muted)
            }
        }
    }
}

/** The plate of a focused video goes this far around it, so its picture stays in line with the search field */
private val PLATE_OUTSET = 8.dp

@Composable
private fun VideoItem(
    modifier: Modifier, forgetLabel: String, onForget: () -> Unit, onClick: () -> Unit,
    content: @Composable BoxScope.(ItemColors) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val colors = if (focused) ItemColors(HomeColors.Focus, HomeColors.Ink, true)
        else ItemColors(Color.Transparent, HomeColors.Text, false)
    Box(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .drawBehind {
                val outset = PLATE_OUTSET.toPx()
                drawRoundRect(colors.plate, Offset(-outset, -outset), Size(size.width + 2 * outset, size.height + 2 * outset),
                    CornerRadius(20.dp.toPx()))
            }
            .combinedClickable(interactionSource = null, indication = null, role = Role.Button,
                onLongClickLabel = forgetLabel, onLongClick = onForget, onClick = onClick)
    ) { content(colors) }
}

private fun timeOf(video: WatchedVideo): String = DateUtils.formatElapsedTime(video.position.toLong())

/** The page of the video as the user left it, or the name of the site until there is a picture */
@Composable
private fun Picture(video: HomeVideo, nameStyle: TextStyle) {
    val picture by produceState<ImageBitmap?>(null, video.picture) { value = video.picture?.let { load(it) } }
    val bitmap = picture
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    } else {
        Box(Modifier.fillMaxSize().background(HomeColors.Raised), Alignment.Center) {
            Label(video.site.take(1).uppercase(), nameStyle, HomeColors.Text)
        }
    }
}

private suspend fun load(file: File): ImageBitmap? = withContext(Dispatchers.IO) {
    BitmapFactory.decodeFile(file.path)?.asImageBitmap()
}

@Composable
private fun Keypad(
    state: HomeState, actions: HomeActions, loadLogo: LogoLoader, focusable: (HomeFocus) -> Modifier, modifier: Modifier
) {
    Column(modifier.background(HomeColors.Panel, RoundedCornerShape(28.dp)).padding(10.dp), Arrangement.spacedBy(6.dp)) {
        for (row in 0..2) {
            KeyRow {
                for (digit in row * 3 + 1..row * 3 + 3) SiteKey(digit, state, actions, loadLogo, focusable)
            }
        }
        KeyRow {
            ActionKey(R.drawable.ic_favorites, stringResource(R.string.bookmarks), focusable(HomeFocus.BOOKMARKS), actions::bookmarks)
            val lastPage = state.lastPage
            if (lastPage != null) {
                PageKey(0, stringResource(R.string.home_last_page), lastPage, loadLogo, focusable(HomeFocus.KEY_0),
                    onLongClick = if (state.canEditSites) ({ actions.addSiteOf(lastPage) }) else null,
                    longClickLabel = stringResource(R.string.add_to_home)) { actions.open(lastPage) }
            } else {
                EmptyKey(0, stringResource(R.string.home_last_page))
            }
            ActionKey(R.drawable.ic_history, stringResource(R.string.history), focusable(HomeFocus.HISTORY), actions::history)
        }
        //long presses are not found by themselves
        if (state.canEditSites && (state.sites.isNotEmpty() || state.lastPage != null)) {
            Label(stringResource(if (state.lastPage != null) R.string.home_keys_hint else R.string.home_keys_hint_sites),
                HomeType.Caption, HomeColors.Muted)
        }
    }
}

@Composable
private fun ColumnScope.KeyRow(keys: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(6.dp), content = keys)
}

private val KeyShape = RoundedCornerShape(19.dp)

@Composable
private fun RowScope.SiteKey(
    digit: Int, state: HomeState, actions: HomeActions, loadLogo: LogoLoader, focusable: (HomeFocus) -> Modifier
) {
    val site = state.sites.getOrNull(digit - 1)
    val modifier = focusable(HomeFocus.ofDigit(digit))
    when {
        site != null -> PageKey(digit, site.name, site.url, loadLogo, modifier,
            onLongClick = if (state.canEditSites) ({ actions.editSite(site) }) else null) { actions.open(site.url) }
        digit == state.addSiteDigit -> Item(modifier.weight(1f).fillMaxHeight(), KeyShape, HomeColors.Panel, HomeColors.Muted,
            outline = HomeColors.Raised, onClick = actions::addSite) { colors ->
            KeyFace(digit, stringResource(R.string.home_add_site), colors.ink) { Icon(R.drawable.ic_add, colors.ink, 36) }
        }
        else -> EmptyKey(digit, "")
    }
}

/** A key that opens a page: the logo and the name of its site, and small the number that opens it */
@Composable
private fun RowScope.PageKey(
    digit: Int, label: String, url: String, loadLogo: LogoLoader, modifier: Modifier,
    onLongClick: (() -> Unit)? = null, longClickLabel: String = stringResource(R.string.edit), onClick: () -> Unit
) {
    Item(modifier.weight(1f).fillMaxHeight(), KeyShape, HomeColors.Raised, HomeColors.Text, onLongClick = onLongClick,
        onLongClickLabel = longClickLabel, onClick = onClick) { colors ->
        KeyFace(digit, label, colors.ink) { Logo(url, if (digit == 0) SiteNames.hostOf(url) ?: label else label, loadLogo) }
    }
}

/** A key with nothing on it: no focus */
@Composable
private fun RowScope.EmptyKey(digit: Int, label: String) {
    Box(Modifier.weight(1f).fillMaxHeight().border(2.dp, HomeColors.Raised, KeyShape)) {
        KeyFace(digit, label, HomeColors.Muted.copy(alpha = 0.6f)) {}
    }
}

/** The icon of the site on a light plate (many are drawn for one), the first letter of its name while there is none */
@Composable
private fun Logo(url: String, name: String, loadLogo: LogoLoader) {
    val logo by produceState<ImageBitmap?>(null, url) { value = loadLogo(url) }
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(HomeColors.Text), Alignment.Center) {
        val bitmap = logo
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, Modifier.size(32.dp), contentScale = ContentScale.Fit)
        } else {
            Label(name.take(1).uppercase(), HomeType.Title, HomeColors.Panel)
        }
    }
}

@Composable
private fun RowScope.ActionKey(@DrawableRes icon: Int, label: String, modifier: Modifier, onClick: () -> Unit) {
    Item(modifier.weight(1f).fillMaxHeight(), KeyShape, HomeColors.Panel, HomeColors.Text, onClick = onClick) { colors ->
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Icon(icon, colors.ink, 30)
            Label(label, HomeType.Label, colors.ink)
        }
    }
}

@Composable
private fun KeyFace(digit: Int, label: String, ink: Color, picture: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            picture()
            Label(digit.toString(), HomeType.Digit, ink)
        }
        Label(label, HomeType.Site, ink, maxLines = 2)
    }
}

/**
 * Something the remote can stand on: OK clicks it, a long OK does [onLongClick]. The change of the focus is drawn at
 * once, without an animation: slow TVs drop frames there, and the eye follows the plate anyway.
 */
@Composable
private fun Item(
    modifier: Modifier, shape: Shape, plate: Color, ink: Color, outline: Color? = null,
    onLongClick: (() -> Unit)? = null, onLongClickLabel: String? = null, onClick: () -> Unit,
    content: @Composable BoxScope.(ItemColors) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val colors = if (focused) ItemColors(HomeColors.Focus, HomeColors.Ink, true) else ItemColors(plate, ink, false)
    Box(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(colors.plate)
            .then(if (outline != null && !focused) Modifier.border(2.dp, outline, shape) else Modifier)
            .combinedClickable(interactionSource = null, indication = null, role = Role.Button,
                onLongClickLabel = if (onLongClick == null) null else onLongClickLabel, onLongClick = onLongClick, onClick = onClick)
    ) { content(colors) }
}

@Composable
private fun Icon(@DrawableRes icon: Int, color: Color, size: Int, modifier: Modifier = Modifier) {
    Image(painterResource(icon), contentDescription = null, modifier.size(size.dp), colorFilter = ColorFilter.tint(color))
}

@Composable
private fun Label(text: String, style: TextStyle, color: Color, maxLines: Int = 1) {
    BasicText(text, style = style.copy(color = color), overflow = TextOverflow.Ellipsis, maxLines = maxLines)
}

/** The palette of the home screen, the same by day and by night: a TV is watched in the dark */
internal object HomeColors {
    val Ground = Color(0xFF0F2E2A)
    val Panel = Color(0xFF17413B)
    val Raised = Color(0xFF215A51)
    val Text = Color(0xFFF2F5EC)
    val Muted = Color(0xFFA3C2B8)
    val Focus = Color(0xFFFFB72B)
    val Ink = Color(0xFF10211E)
}

internal object HomeType {
    val Brand = TextStyle(fontFamily = HomeFonts.Wide, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 32.sp)
    val Clock = TextStyle(fontFamily = HomeFonts.Text, fontSize = 17.sp, lineHeight = 20.sp)
    val Title = TextStyle(fontFamily = HomeFonts.Text, fontWeight = FontWeight.SemiBold, fontSize = 25.sp, lineHeight = 28.sp)
    val Body = TextStyle(fontFamily = HomeFonts.Text, fontSize = 19.sp, lineHeight = 22.sp)
    val Label = TextStyle(fontFamily = HomeFonts.Text, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 20.sp)
    val Caption = TextStyle(fontFamily = HomeFonts.Text, fontSize = 16.sp, lineHeight = 20.sp)
    val Site = TextStyle(fontFamily = HomeFonts.Text, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 21.sp)
    val Digit = TextStyle(fontFamily = HomeFonts.Text, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 20.sp)
}
