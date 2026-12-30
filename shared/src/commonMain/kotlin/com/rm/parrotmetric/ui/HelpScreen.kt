package com.rm.parrotmetric.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class ManualView { Contents, Index, Search, Article }

internal class ManualPage(val view: ManualView, val topic: Topic? = null, query: String = "") {
    val scroll = LazyListState((topic?.block ?: -1) + 1)
    var query by mutableStateOf(query)
}

/** Each visit keeps its position, including a search and its results. */
internal class ManualReader {
    private val history = mutableListOf<ManualPage>()
    var tutorial: ManualPage? = null
        private set
    var page by mutableStateOf(ManualPage(ManualView.Contents))
        private set

    fun resumeTutorial() {
        val last = tutorial ?: return
        history.add(page)
        page = last
    }

    fun start(topic: Topic?) {
        history.clear()
        page = if (topic == null) ManualPage(ManualView.Contents) else ManualPage(ManualView.Article, topic)
    }

    fun visit(view: ManualView, topic: Topic? = null) {
        if (view == page.view && topic == page.topic) {
            page.scroll.requestScrollToItem((topic?.block ?: -1) + 1)
            return
        }
        if (history.size >= 64) history.removeAt(0)
        history.add(page)
        page = ManualPage(view, topic, if (view == ManualView.Article) page.query else "")
        if (topic?.section?.tutorial == true) tutorial = page
    }

    fun read(topic: Topic) = visit(ManualView.Article, topic)
    fun back(): Boolean {
        page = history.removeLastOrNull() ?: return false
        if (page.topic?.section?.tutorial == true) tutorial = page
        return true
    }
}

internal val LocalToolHelp = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
internal fun HelpScreen(reader: ManualReader, onBack: () -> Unit, openExample: (String) -> Unit) {
    val page = reader.page
    var example by remember { mutableStateOf<ManualBlock?>(null) }
    // Block touches on the model behind the manual without taking focus from Search.
    BoxWithConstraints(Modifier.fillMaxSize().background(Palette.ground).pointerInput(Unit) {}.safeDrawingPadding().imePadding()) {
        val wide = maxWidth >= 920.dp
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (!reader.back()) onBack() }) { Icon(Icons.back, "Back", tint = Palette.text) }
                if (this@BoxWithConstraints.maxWidth >= 480.dp) Text("Manual", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Palette.text)
                Spacer(Modifier.weight(1f))
                for (view in listOf(ManualView.Contents, ManualView.Index, ManualView.Search)) {
                    TextButton(
                        onClick = { reader.visit(view) },
                        contentPadding = PaddingValues(horizontal = 7.dp),
                        colors = ButtonDefaults.textButtonColors(
                            containerColor = if (page.view == view) Palette.raised else Palette.ground,
                        ),
                    ) { Text(view.name, maxLines = 1) }
                }
                IconButton(onClick = onBack) { Icon(Icons.close, "Close manual", tint = Palette.muted) }
            }
            Row(Modifier.fillMaxSize()) {
                if (wide && page.topic != null) {
                    val sidebar = rememberLazyListState()
                    LaunchedEffect(page.topic.section) {
                        val i = readingOrder.indexOf(page.topic.section)
                        if (sidebar.layoutInfo.visibleItemsInfo.none { it.index == i }) sidebar.scrollToItem(i)
                    }
                    LazyColumn(Modifier.width(264.dp).fillMaxHeight().background(Palette.surface), state = sidebar, contentPadding = PaddingValues(10.dp)) {
                        items(readingOrder) { section ->
                            Surface(
                                onClick = { reader.read(Topic(section)) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (section == page.topic.section) Palette.line else Palette.surface,
                            ) {
                                Text(section.title, Modifier.fillMaxWidth().padding(12.dp), fontSize = 14.sp,
                                    color = if (section == page.topic.section) Palette.mint else Palette.text)
                            }
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    key(page) {
                        Column(Modifier.widthIn(max = 760.dp).fillMaxSize().padding(horizontal = 16.dp)) {
                            when (page.view) {
                                ManualView.Contents -> Contents(reader)
                                ManualView.Search, ManualView.Index -> Lookup(reader)
                                ManualView.Article -> Article(reader) { example = it }
                            }
                        }
                    }
                }
            }
        }
    }
    example?.let { block ->
        AlertDialog(
            onDismissRequest = { example = null },
            title = { Text("Open an editable copy?") },
            text = { Text("This replaces the design under Continue. Save a separate copy of your work first if you need it.") },
            confirmButton = { TextButton(onClick = { example = null; openExample(block.target) }) { Text("Open copy") } },
            dismissButton = { TextButton(onClick = { example = null }) { Text("Cancel") } },
            containerColor = Palette.raised,
        )
    }
}

@Composable
private fun Contents(reader: ManualReader) {
    LazyColumn(state = reader.page.scroll, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        reader.tutorial?.topic?.let { last ->
            item {
                TextButton(onClick = reader::resumeTutorial) { Text("Keep reading · ${last.section.title}") }
            }
        }
        item { Title("Learn by making a part") }
        items(Manual.sections.filter { it.tutorial }) { section -> ChapterCard(section, reader) }
        item { Title("Reference") }
        items(Manual.sections.filterNot { it.tutorial }) { section -> ChapterCard(section, reader) }
    }
}

@Composable
private fun Title(text: String) {
    Text(text, Modifier.padding(top = 10.dp, bottom = 4.dp), fontSize = 22.sp, lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold, color = Palette.text)
}

@Composable
private fun ChapterCard(section: ManualSection, reader: ManualReader) {
    Surface(onClick = { reader.read(Topic(section)) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = Palette.surface) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(section.title, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = Palette.mint)
            Text(section.summary, fontSize = 14.sp, lineHeight = 20.sp, color = Palette.muted)
        }
    }
}

@Composable
private fun Lookup(reader: ManualReader) {
    val page = reader.page
    val search = page.view == ManualView.Search
    if (search) {
        val focus = remember { FocusRequester() }
        OutlinedTextField(
            value = page.query,
            onValueChange = { page.query = it; page.scroll.requestScrollToItem(0) },
            modifier = Modifier.fillMaxWidth().focusRequester(focus).padding(bottom = 8.dp),
            label = { Text("Search the manual") },
            singleLine = true,
            trailingIcon = {
                if (page.query.isNotEmpty()) IconButton(onClick = { page.query = "" }) {
                    Icon(Icons.close, "Clear search")
                }
            },
        )
        LaunchedEffect(Unit) { if (page.query.isEmpty()) focus.requestFocus() }
    }
    val terms = remember(page.query) { searchTerms(page.query) }
    val matches = remember(terms) { if (search) searchManual(terms) else topicIndex }
    if (!search) {
        val letters = remember { matches.map { it.title.first().uppercaseChar() }.distinct() }
        LazyRow {
            items(letters) { letter ->
                TextButton(
                    onClick = { page.scroll.requestScrollToItem(matches.indexOfFirst { it.title.first().uppercaseChar() == letter }) },
                    modifier = Modifier.width(44.dp), contentPadding = PaddingValues(0.dp),
                ) { Text(letter.toString()) }
            }
        }
    }
    LazyColumn(state = page.scroll, contentPadding = PaddingValues(bottom = 24.dp)) {
        if (search && terms.isNotEmpty() && matches.isEmpty()) {
            item { Text("No matches. Try a shorter name or one word.", color = Palette.muted) }
        }
        items(matches.size) { i ->
            val entry = matches[i]
            val letter = entry.title.first().uppercaseChar()
            if (!search && (i == 0 || matches[i - 1].title.first().uppercaseChar() != letter)) Title(letter.toString())
            Surface(onClick = { reader.read(entry.topic) }, color = Palette.ground, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 10.dp)) {
                    val text = entry.title
                    val first = terms.map { text.indexOf(it, ignoreCase = true) }.filter { it >= 0 }.minOrNull() ?: 0
                    val preview = if (first < 48) text else "…" + text.substring(text.indexOf(' ', first - 36).takeIf { it in 0 until first }?.plus(1) ?: first)
                    Text(markMatches(AnnotatedString(preview), terms), fontSize = 16.sp, lineHeight = 22.sp,
                        maxLines = 3, overflow = TextOverflow.Ellipsis, color = Palette.text)
                    val heading = entry.topic.heading?.takeIf { it != text }
                    if (text != entry.topic.section.title) Text(listOfNotNull(entry.topic.section.title, heading).joinToString("  /  "), color = Palette.muted, fontSize = 13.sp)
                }
            }
            HorizontalDivider(color = Palette.line)
        }
    }
}

@Composable
private fun Article(reader: ManualReader, onExample: (ManualBlock) -> Unit) {
    val page = reader.page
    val topic = page.topic ?: return
    val section = topic.section
    val terms = remember { searchTerms(page.query) }
    val chapters = readingOrder
    val index = chapters.indexOf(section)
    val current by remember { derivedStateOf { Topic(section, page.scroll.firstVisibleItemIndex - 1).heading } }
    if (topic.block >= 0 || current != null) {
        Text(listOfNotNull(section.title, current).joinToString("  /  "), color = Palette.muted,
            fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 6.dp))
    }
    LazyColumn(state = page.scroll, verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Title(section.title)
            Text(markMatches(AnnotatedString(section.summary), terms), color = Palette.muted, fontSize = 16.sp, lineHeight = 22.sp)
        }
        items(section.blocks) { block ->
            when (block.kind) {
                ManualKind.Figure -> Illustration(block)
                ManualKind.Example -> Button(onClick = { onExample(block) }) { Text(block.text) }
                else -> ManualLine(block, reader, terms)
            }
        }
        item {
            HorizontalDivider(color = Palette.line)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for ((offset, label) in listOf(-1 to "Previous", 1 to "Next")) {
                    val to = chapters.getOrNull(index + offset)
                    if (to == null) Spacer(Modifier.weight(1f))
                    else TextButton(onClick = { reader.read(Topic(to)) }, modifier = Modifier.weight(1f)) {
                        Text("$label · ${to.title}")
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualLine(block: ManualBlock, reader: ManualReader, terms: List<String>) {
    val step = block.kind == ManualKind.Step
    val source = if (step) block.text.substringAfter(". ") else block.text
    val text = remember(block, terms) { markMatches(manualText(source, reader::read), terms) }
    if (block.heading) {
        Text(text, Modifier.padding(top = 8.dp), fontSize = if (block.kind == ManualKind.Heading) 20.sp else 17.sp,
            lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, color = Palette.mint)
    } else Row(Modifier.fillMaxWidth()) {
        if (step || block.kind == ManualKind.Bullet) {
            val mark = if (step) block.text.substringBefore(' ') else "•"
            Text(mark, Modifier.widthIn(min = if (step) 28.dp else 18.dp), fontSize = 16.sp,
                lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = Palette.mint)
        }
        Text(text, fontSize = 16.sp, lineHeight = 24.sp, color = Palette.text)
    }
}

private fun markMatches(source: AnnotatedString, terms: List<String>): AnnotatedString {
    if (terms.isEmpty()) return source
    return buildAnnotatedString {
        append(source)
        for (term in terms) {
            var from = 0
            while (true) {
                val start = source.text.indexOf(term, from, ignoreCase = true)
                if (start == -1) break
                from = start + term.length
                addStyle(SpanStyle(background = Palette.yellow, color = Palette.ink), start, from)
            }
        }
    }
}

private val formatting = Regex("""\*\*([^*]+)\*\*|`([^`]+)`""")

internal fun manualText(source: String, read: (Topic) -> Unit): AnnotatedString = buildAnnotatedString {
    fun styled(text: String) {
        var at = 0
        for (match in formatting.findAll(text)) {
            append(text.substring(at, match.range.first))
            val (bold, code) = match.destructured
            if (bold.isNotEmpty()) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = Palette.mint)) { append(bold) }
            else withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(code) }
            at = match.range.last + 1
        }
        append(text.substring(at))
    }
    var at = 0
    for (match in manualLink.findAll(source)) {
        styled(source.substring(at, match.range.first))
        val (label, link) = match.destructured
        val style = SpanStyle(color = Palette.sketch, textDecoration = TextDecoration.Underline)
        withLink(LinkAnnotation.Clickable(link, TextLinkStyles(style)) { read(linkedTopic(link)) }) { styled(label) }
        at = match.range.last + 1
    }
    styled(source.substring(at))
}
