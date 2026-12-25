package app.nachzug.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import app.nachzug.AppModel
import app.nachzug.Screen
import app.nachzug.core.Coach
import app.nachzug.core.Quality
import app.nachzug.core.Review
import app.nachzug.core.german
import app.nachzug.core.numbers
import app.nachzug.core.t
import app.nachzug.data.Outcome
import app.nachzug.data.SavedGame
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun App(model: AppModel, onPaste: () -> Unit, onOpenFile: () -> Unit) = Theme {
    BackHandler(model.screen != Screen.Home) { model.back() }
    Column(Modifier.fillMaxSize().background(Surface1).statusBarsPadding()) {
        when (val s = model.screen) {
            Screen.Home -> Home(model, onPaste, onOpenFile)
            is Screen.Loading -> Loading(s, model)
            is Screen.Summary -> Summary(s.game, model)
            is Screen.Review -> ReviewScreen(s, model)
        }
    }
    model.message?.let { Dialog(it, "OK", onConfirm = { model.message = null }, onDismiss = { model.message = null }) }
}

@Composable
private fun Dialog(text: String, confirm: String, title: String? = null, cancel: Boolean = false, onConfirm: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = Surface2,
    title = title?.let { { Text(it, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = Ink, fontFamily = AppFont) } },
    text = { Text(text, color = Soft, fontFamily = AppFont, fontSize = 15.sp, lineHeight = 21.sp) },
    confirmButton = { TextButton(onConfirm) { Text(confirm, fontFamily = AppFont, fontWeight = FontWeight.SemiBold) } },
    dismissButton = if (cancel) { { TextButton(onDismiss) { Text(t("Abbrechen", "Cancel"), fontFamily = AppFont) } } } else null,
)

// ---------- Building blocks ----------

@Composable
private fun Bar(title: String, onBack: (() -> Unit)? = null, action: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().background(Surface1).height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(48.dp)) { if (onBack != null) GlyphButton(Glyph.BACK, t("Zurück", "Back"), onBack) }
    Text(title, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    Box(Modifier.size(48.dp)) { action() }
}

@Composable
private fun GlyphButton(glyph: Glyph, label: String, onClick: () -> Unit, modifier: Modifier = Modifier.size(48.dp), enabled: Boolean = true, mirrored: Boolean = false) = Box(
    modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { Icon(glyph, if (enabled) Muted else Muted.copy(alpha = .35f), if (mirrored) Modifier.graphicsLayer(scaleX = -1f) else Modifier) }

@Composable
private fun ActionButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true, enabled: Boolean = true, small: Boolean = false) = Box(
    modifier.heightIn(min = if (small) 52.dp else 56.dp).clip(RoundedCornerShape(14.dp)).background(if (primary && enabled) Go else Surface2)
        .clickable(enabled, role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
) {
    Text(text, Modifier.padding(horizontal = 6.dp), color = when { !enabled -> Muted; primary -> OnGo; else -> Ink },
        fontSize = if (small) 15.sp else 17.sp, lineHeight = if (small) 17.sp else 21.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = if (small) 2 else 1)
}

private fun percent(v: Double) = String.format(numbers, "%.1f", v)

private fun subtitle(g: SavedGame): String {
    val d = g.date.split('.', '-').takeIf { it.size == 3 }
    val date = when {
        d == null || d[0].toIntOrNull() == null -> null
        d[1].toIntOrNull() == null -> d[0]
        d[2].toIntOrNull() == null -> t("${d[1]}.${d[0]}", "${d[0]}-${d[1]}")
        !german -> d.joinToString("-")
        else -> "${d[2]}.${d[1]}.${d[0]}"
    }
    return listOfNotNull(date, if (g.review == null) t("noch nicht analysiert", "not analysed yet") else g.review.opening?.let(Coach::opening)).joinToString(", ")
}

// ---------- Screens ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ColumnScope.Home(model: AppModel, onPaste: () -> Unit, onOpenFile: () -> Unit) {
    var remove by remember { mutableStateOf<SavedGame?>(null) }
    Bar("Nachzug")
    Column(
        Modifier.weight(1f).fillMaxWidth().background(Ground).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp, 18.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionButton(t("PGN einfügen", "Paste PGN"), onPaste, Modifier.fillMaxWidth())
            ActionButton(t("PGN-Datei öffnen", "Open PGN file"), onOpenFile, Modifier.fillMaxWidth(), primary = false)
        }
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Heading(t("Dein Benutzername", "Your username"))
            UserField(model)
        }
        Column {
            Heading(t("Deine Partien", "Your games"))
            if (model.games.isEmpty()) {
                Text(t("Hier erscheinen deine analysierten Partien.", "Your analysed games will appear here."), Modifier.padding(vertical = 8.dp), color = Muted)
                ActionButton(t("Beispielpartie ansehen", "View example game"), { model.importExample() }, Modifier.fillMaxWidth(), primary = false)
            }
            for (g in model.games) key(g.id) {
                Row(
                    Modifier.fillMaxWidth().combinedClickable(onLongClickLabel = t("Löschen", "Delete"), onLongClick = { remove = g }) { model.open(g) }.padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val own = g.playedWhite(model.user)
                    if (own != null) Side(own, Modifier.semantics { contentDescription = if (own) t("Du mit Weiß", "You as White") else t("Du mit Schwarz", "You as Black") })
                    Column(Modifier.weight(1f)) {
                        Text(if (own == false) "${g.black} – ${g.white}" else "${g.white} – ${g.black}", fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(subtitle(g), color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    when (g.outcome(model.user)) {
                        Outcome.WON -> Text(t("Gewonnen", "Won"), color = Quality.BEST.color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Outcome.LOST -> Text(t("Verloren", "Lost"), color = Quality.MISS.color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Outcome.DRAW -> Text(t("Remis", "Draw"), color = Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        null -> Text(g.result, color = Muted, fontSize = 13.sp)
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Surface2))
            }
        }
    }
    remove?.let { g ->
        Dialog(t("${g.white} – ${g.black} wird aus Nachzug entfernt.", "${g.white} – ${g.black} will be removed from Nachzug."), t("Löschen", "Delete"), t("Partie löschen?", "Delete game?"), true, { model.delete(g); remove = null }) { remove = null }
    }
}

@Composable
private fun UserField(model: AppModel) {
    val focus = LocalFocusManager.current
    var text by remember { mutableStateOf(model.user) }
    BasicTextField(
        text, { text = it; model.rename(it) }, Modifier.fillMaxWidth().semantics { contentDescription = t("Benutzername", "Username") },
        textStyle = TextStyle(color = Ink, fontFamily = AppFont, fontSize = 16.sp, fontWeight = FontWeight.Medium), singleLine = true, cursorBrush = SolidColor(Go),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
    ) { field ->
        Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(9.dp)).background(Surface2).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) Text(t("Name eingeben", "Enter name"), color = Muted, fontSize = 16.sp)
            field()
        }
    }
}

/** Small square in the side's colour. */
@Composable
private fun Side(white: Boolean, modifier: Modifier = Modifier) = Box(
    modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF788597)).padding(1.dp).clip(RoundedCornerShape(2.dp)).background(if (white) WhiteSide else BlackSide),
)

@Composable
private fun Heading(t: String) = Text(t, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun ColumnScope.Loading(s: Screen.Loading, model: AppModel) {
    val view = LocalView.current
    DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val total = s.parsed.moves.size
    val done = (s.wins.size - 1).coerceAtLeast(0)
    val last = s.parsed.moves.getOrNull(done - 1)
    Bar(t("Partie wird analysiert", "Analysing game"), { model.back() })
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(Ground)) {
        val side = min(maxWidth, maxHeight - 200.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Board(s.boards[done], side, last?.from, last?.to)
            Graph(s.wins, emptyList(), total, null, Modifier.fillMaxWidth().height(80.dp))
            Column(Modifier.fillMaxWidth().padding(16.dp, 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val progress by animateFloatAsState(done / total.toFloat(), label = t("Fortschritt", "Progress"))
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Surface2)) {
                    Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(Go))
                }
                Heading(t("Zug $done von $total", "Move $done of $total"))
                Text(t("Stockfish rechnet auf deinem Handy. Dafür ist kein Internet nötig.", "Stockfish runs on your phone. No internet needed."), color = Muted)
            }
        }
    }
}

@Composable
private fun ColumnScope.Summary(game: SavedGame, model: AppModel) {
    val r = game.review!!
    // The user's side is on the left, otherwise White
    val left = game.playedWhite(model.user) ?: true
    Bar(t("Übersicht", "Overview"), { model.back() })
    ReviewGraph(r, null, 84.dp) { model.go(game, it) }
    Column(Modifier.weight(1f).fillMaxWidth().background(Ground).verticalScroll(rememberScrollState()).padding(16.dp, 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (white in listOf(left, !left)) {
                if (white) Accuracy(game.white, r.accuracyWhite, WhiteSide, Ground, Modifier.weight(1f))
                else Accuracy(game.black, r.accuracyBlack, BlackSide, Ink, Modifier.weight(1f))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (q in Quality.entries - Quality.FORCED) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Coach.name(q), Modifier.weight(1f))
                Count(r.moves.count { it.quality == q && it.white == left }, q)
                Badge(q, 23.dp)
                Count(r.moves.count { it.quality == q && it.white != left }, q)
            }
        }
    }
    Box(Modifier.fillMaxWidth().background(Surface1).navigationBarsPadding().padding(16.dp, 12.dp)) {
        ActionButton(t("Züge durchgehen", "Go through moves"), { model.go(game, -1) }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Accuracy(name: String, value: Double, ground: Color, ink: Color, modifier: Modifier) = Column(
    modifier.clip(RoundedCornerShape(8.dp)).background(ground).padding(12.dp, 10.dp), horizontalAlignment = Alignment.CenterHorizontally,
) {
    Text(name, color = ink, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(percent(value), color = ink, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
    Text(t("Genauigkeit", "Accuracy"), color = ink, fontSize = 13.sp, lineHeight = 17.sp)
}

@Composable
private fun Count(n: Int, q: Quality) = Text("$n", Modifier.width(48.dp), color = if (n == 0) Faint else q.color, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)

@Composable
private fun ReviewGraph(r: Review, current: Int?, height: Dp, onPick: (Int) -> Unit) = Graph(
    listOf(r.startWin) + r.moves.map { it.win }, r.moves.map { it.quality }, r.moves.size, current,
    Modifier.fillMaxWidth().height(height).pointerInput(r) {
        detectTapGestures { onPick(((it.x / size.width * r.moves.size).roundToInt() - 1).coerceIn(0, r.moves.lastIndex)) }
    },
)

private val WITH_ARROW = setOf(Quality.GOOD, Quality.INACCURACY, Quality.MISTAKE, Quality.MISS, Quality.BLUNDER)

@Composable
private fun ColumnScope.ReviewScreen(s: Screen.Review, model: AppModel) {
    val r = s.game.review!!
    val m = r.moves.getOrNull(s.index)
    val step = s.line?.let { m?.best?.getOrNull(it) }
    val mate = m?.missedMate
    val flipped = model.flipped
    LaunchedEffect(s.index, s.line, model.playing) {
        if (model.playing && s.line != null) { delay(1400); model.playNext() }
    }
    // The piece only slides when moving forward
    var previous by remember { mutableStateOf(s) }
    val forward = s.index > previous.index || (s.line ?: -1) > (previous.line ?: -1)
    SideEffect { previous = s }

    Bar(when { step == null -> t("Partieanalyse", "Game analysis"); mate != null -> t("Matt in $mate", "Mate in $mate"); else -> t("Bester Zug", "Best move") }, { model.back() }) { GlyphButton(Glyph.FLIP, t("Brett drehen", "Flip board"), { model.flip() }) }

    // Comment
    Row(Modifier.fillMaxWidth().heightIn(min = 98.dp).padding(12.dp, 4.dp, 12.dp, 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Badge(when { step != null -> Quality.BEST; m != null -> m.quality; else -> Quality.BOOK }, 42.dp)
        Column(Modifier.weight(1f)) {
            Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                val title = when { step != null -> Coach.notation(step.san); m != null -> Coach.title(m); else -> t("Grundstellung", "Starting position") }
                Text(title, Modifier.weight(1f), color = if (m != null && step == null) lerp(m.quality.color, Color.White, .22f) else Ink,
                    fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
                if (step != null) Text("${s.line + 1} / ${m!!.best.size}", color = Muted, fontSize = 13.sp)
                else if (m != null) {
                    val negative = m.win < 50
                    Text(Coach.eval(m), Modifier.clip(RoundedCornerShape(5.dp)).background(if (negative) BlackSide else Ink).padding(8.dp, 2.dp),
                        color = if (negative) Ink else Ground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            val body = when {
                step != null -> buildAnnotatedString {
                    append((if (mate != null) t("So geht Matt in $mate", "How to mate in $mate") else t("Beste Fortsetzung", "Best line")) + t(" statt ", " instead of ") + "${Coach.notation(m!!.san)}: ")
                    m.best.forEachIndexed { i, b ->
                        if (i > 0) append(" ")
                        if (i == s.line) withStyle(SpanStyle(Color.White, fontWeight = FontWeight.Bold)) { append(Coach.notation(b.san)) } else append(Coach.notation(b.san))
                    }
                }
                m != null -> buildAnnotatedString { append(Coach.text(m, r.opening)) }
                else -> buildAnnotatedString { append(t("Tippe auf „Weiter“, um die Partie Zug für Zug durchzugehen.", "Tap “Next” to go through the game move by move.")) }
            }
            Text(body, color = Soft, fontSize = 14.sp, lineHeight = 19.sp)
        }
    }

    // Advantage bar
    val win = (if (step != null) r.moves.getOrNull(s.index - 1)?.win else m?.win) ?: r.startWin
    val share by animateFloatAsState(win.toFloat() / 100, label = t("Vorteil", "Advantage"))
    Box(Modifier.fillMaxWidth().height(10.dp).background(BlackSide)) { Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(WhiteSide)) }

    // Board: as large as the space between the fixed bars allows
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(Ground), contentAlignment = Alignment.Center) {
        val side = min(maxWidth, maxHeight - 68.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Player(s.game, white = flipped)
            when {
                step != null -> Board(step.board, side, step.from, step.to, Quality.BEST, s.line == 0, null, flipped, forward)
                m != null -> Board(m.board, side, m.from, m.to, m.quality, true, m.best.firstOrNull()?.takeIf { m.quality in WITH_ARROW }?.let { it.from to it.to }, flipped, forward)
                else -> Board(r.startBoard, side, flipped = flipped)
            }
            Player(s.game, white = !flipped)
        }
    }

    // Move list
    val list = rememberLazyListState()
    LaunchedEffect(s.index) {
        val i = s.index.coerceAtLeast(0)
        val width = list.layoutInfo.viewportSize.width
        val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == i }?.size ?: (width / 4)
        list.animateScrollToItem(i, -(width - item) / 2)
    }
    LazyRow(Modifier.fillMaxWidth().height(46.dp), list, PaddingValues(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        itemsIndexed(r.moves) { i, x ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (x.white || i == 0) Text("${x.number}${if (x.white) "." else "…"}", Modifier.padding(start = 6.dp, end = 3.dp), color = Muted, fontSize = 13.sp)
                Row(
                    Modifier.clip(RoundedCornerShape(5.dp)).background(if (i == s.index) Surface3 else Color.Transparent).clickable { model.go(s.game, i) }.padding(7.dp, 7.dp),
                    Arrangement.spacedBy(5.dp), Alignment.CenterVertically,
                ) {
                    Badge(x.quality, 16.dp)
                    Text(Coach.notation(x.san), fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
    ReviewGraph(r, s.index, 46.dp) { model.go(s.game, it) }

    // Controls
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(8.dp, 8.dp, 8.dp, 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        val nav = Modifier.weight(1f).height(52.dp)
        val atEnd = s.index >= r.moves.lastIndex
        GlyphButton(Glyph.FIRST, t("Zum Anfang", "To start"), { model.go(s.game, -1) }, nav, s.index >= 0)
        GlyphButton(Glyph.BACK, t("Zurück", "Back"), { model.step(-1) }, nav, s.index >= 0)
        if (step != null) ActionButton(t("Zur Partie", "Back to game"), { model.showBest(false) }, Modifier.weight(1.9f), small = true)
        else ActionButton(if (mate != null) t("Matt in $mate zeigen", "Show mate in $mate") else t("Bester Zug", "Best move"), { model.showBest(true) }, Modifier.weight(1.9f), small = true,
            enabled = m != null && m.best.isNotEmpty() && (mate != null || m.quality in WITH_ARROW || m.quality == Quality.EXCELLENT))
        GlyphButton(Glyph.NEXT, t("Weiter", "Next"), { model.step(1) }, nav, if (step != null) s.line < m!!.best.lastIndex else !atEnd)
        GlyphButton(Glyph.LAST, t("Zum Ende", "To end"), { model.go(s.game, r.moves.lastIndex) }, nav, !atEnd)
    }
}

@Composable
private fun Player(game: SavedGame, white: Boolean) = Row(
    Modifier.fillMaxWidth().height(34.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically,
) {
    Side(white)
    Text(if (white) game.white else game.black, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(percent(if (white) game.review!!.accuracyWhite else game.review!!.accuracyBlack), color = Muted, fontSize = 14.sp)
}
