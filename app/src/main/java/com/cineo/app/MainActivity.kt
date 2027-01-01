package com.cineo.app

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.viewModels
import coil.compose.AsyncImage
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.composed
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext

val Bg = Color(0xFF0E0D13)
val Card = Color(0xFF1C1A24)
val Accent = Color(0xFF8B6CFF)
val Gold = Color(0xFFFFB547)

class MainActivity : AppCompatActivity() {
    private val vm: AppVm by viewModels()
    override fun onResume() { super.onResume(); vm.resumeTick++; vm.checkUpdate() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Cast.context(this) // démarre la découverte des Chromecast
        setContent {
            var splash by rememberSaveable { mutableStateOf(true) }
            val haptic = LocalHapticFeedback.current
            val openMenu = remember { { i: Item -> haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.menu = i } }
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Bg, surface = Bg, secondary = Gold)) {
                CompositionLocalProvider(LocalContentColor provides Color.White, LocalItemMenu provides openMenu) {
                    App(vm)
                    if (splash) SplashScreen { splash = false }
                }
            }
        }
    }
}

@Composable
fun App(vm: AppVm) {
    LaunchedEffect(vm.creds) {
        while (vm.creds != null) { vm.refreshConns(); delay(15_000) }
    }
    if (vm.creds == null) { LoginScreen(vm); return }
    if (vm.profile == null) { ProfilesScreen(vm); return }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf<Pair<String, ImageVector>>(
        "Accueil" to Icons.Filled.Home, "Films" to Icons.Filled.Movie, "Séries" to Icons.Filled.Tv,
        "Direct" to Icons.Filled.LiveTv, "Recherche" to Icons.Filled.Search,
    )
    BackHandler(vm.detail == null && tab != 0) { tab = 0 }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.notice) {
        val n = vm.notice ?: return@LaunchedEffect
        val r = snack.showSnackbar(n.text, if (n.undo != null) "Annuler" else null,
            duration = if (n.undo != null) SnackbarDuration.Long else SnackbarDuration.Short)
        if (r == SnackbarResult.ActionPerformed) n.undo?.invoke()
        if (vm.notice === n) vm.notice = null
    }
    Box(Modifier.fillMaxSize().background(Bg)) {
        Scaffold(
            containerColor = Bg,
            snackbarHost = {
                SnackbarHost(snack) { Snackbar(it, containerColor = Color(0xFF2A2735), contentColor = Color.White, actionColor = Gold) }
            },
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF15131C)) {
                    tabs.forEachIndexed { i, (label, icon) ->
                        NavigationBarItem(
                            selected = tab == i, onClick = { tab = i },
                            icon = { Icon(icon, null) }, label = { Text(label, fontSize = 11.sp) },
                        )
                    }
                }
            },
        ) { pad ->
            // Haut géré par chaque écran (statusBarsPadding) : seul le bas vient du Scaffold
            Box(Modifier.padding(bottom = pad.calculateBottomPadding()).fillMaxSize()) {
                when {
                    vm.busy && vm.movies.isEmpty() && vm.live.isEmpty() ->
                        Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                    vm.movies.isEmpty() && vm.series.isEmpty() && vm.live.isEmpty() ->
                        Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                            Text(vm.error ?: "Aucun contenu chargé", textAlign = TextAlign.Center)
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = { vm.loadAll() }) { Text("Réessayer") }
                            TextButton(onClick = { vm.logout() }) { Text("Changer de compte") }
                        }
                    else -> when (tab) {
                        0 -> HomeScreen(vm)
                        1 -> CatalogScreen(vm, "Films", vm.movieCats, vm.moviesByCat)
                        2 -> CatalogScreen(vm, "Séries", vm.seriesCats, vm.seriesByCat)
                        3 -> LiveScreen(vm)
                        else -> SearchScreen(vm)
                    }
                }
            }
        }
        vm.detail?.let { d ->
            BackHandler { vm.detail = null }
            DetailScreen(vm, d)
        }
        vm.pendingPlay?.let { act ->
            AlertDialog(
                onDismissRequest = { vm.pendingPlay = null }, containerColor = Card,
                icon = { Icon(Icons.Filled.Warning, null, tint = Gold) },
                title = { Text("Quelqu'un regarde déjà") },
                text = { Text("Connexions en cours : ${vm.conns.first} sur ${vm.conns.second} autorisée(s). " +
                    "Lancer la lecture peut couper l'autre écran ou être refusé par le serveur.") },
                confirmButton = { TextButton(onClick = { vm.pendingPlay = null; act() }) { Text("Regarder quand même") } },
                dismissButton = { TextButton(onClick = { vm.pendingPlay = null }) { Text("Annuler") } },
            )
        }
        vm.menu?.let { ItemMenu(vm, it) { vm.menu = null } }
    }
}

/** Badge live : connexions en cours / autorisées, en or quand la limite est atteinte. */
@Composable
fun ConnsChip(active: Int, max: Int) {
    val full = active >= max
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = (if (full) Gold else Accent).copy(alpha = 0.2f),
        modifier = Modifier.padding(end = 6.dp),
    ) {
        Text(
            "● $active/$max connexions", Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            color = if (full) Gold else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        )
    }
}

// ---------- Connexion ----------
@Composable
fun LoginScreen(vm: AppVm) {
    var m3u by rememberSaveable { mutableStateOf(false) }
    var server by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    var renaming by remember { mutableStateOf<Creds?>(null) }
    var newName by remember { mutableStateOf("") }
    renaming?.let { a ->
        AlertDialog(
            onDismissRequest = { renaming = null }, containerColor = Card,
            title = { Text("Nom de la connexion") },
            text = { OutlinedTextField(newName, { newName = it }, singleLine = true, placeholder = { Text("Ex : Salon") }) },
            confirmButton = { TextButton(onClick = { vm.renameAccount(a, newName); renaming = null }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Annuler") } },
        )
    }
    Column(
        Modifier.fillMaxSize()
            .paint(painterResource(R.drawable.login_fanart), contentScale = ContentScale.Crop)
            .background(Brush.verticalGradient(listOf(Bg.copy(alpha = 0.45f), Bg.copy(alpha = 0.88f), Bg.copy(alpha = 0.8f))))
            .systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Logo(40)
        Spacer(Modifier.height(24.dp))
        if (vm.accounts.isNotEmpty()) {
            Text("Comptes enregistrés", color = Color.Gray, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
            vm.accounts.forEach { a ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(8.dp)).background(Card).tvFocus(RoundedCornerShape(8.dp))
                    .clickable(enabled = !vm.busy) { vm.login(a.server, a.user, a.pass, a.m3u) }.padding(14.dp, 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (a.m3u) Icons.Filled.List else Icons.Filled.LiveTv, null, tint = Gold)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(vm.accountNames[a.encode()] ?: a.server.substringAfter("://").substringBefore("/"), color = Color.White, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (a.m3u) "Playlist M3U" else "Xtream · ${a.user}", color = Color.Gray, fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { renaming = a; newName = vm.accountNames[a.encode()] ?: "" }) { Icon(Icons.Filled.Edit, "Renommer", tint = Color.Gray) }
                    IconButton(onClick = { vm.forgetAccount(a) }) { Icon(Icons.Filled.Close, "Oublier", tint = Color.Gray) }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        TabRow(if (m3u) 1 else 0, containerColor = Color.Transparent) {
            Tab(!m3u, { m3u = false }, text = { Text("Xtream Codes") })
            Tab(m3u, { m3u = true }, text = { Text("Lien M3U") })
        }
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(server, { server = it }, label = { Text(if (m3u) "URL de la playlist M3U" else "Serveur (http://hote:port)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
        if (!m3u) {
            OutlinedTextField(user, { user = it }, label = { Text("Nom d'utilisateur") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pass, { pass = it }, label = { Text("Mot de passe") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(20.dp))
        Button(onClick = { vm.login(server, user, pass, m3u) }, enabled = !vm.busy && server.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(8.dp)) {
            if (vm.busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text("Se connecter", fontWeight = FontWeight.Bold)
        }
        vm.error?.let { Spacer(Modifier.height(12.dp)); Text(it, color = Color(0xFFFF6B6B), textAlign = TextAlign.Center) }
    }
}

@Composable
fun Logo(size: Int) = Text(
    "CINÉO", color = Gold, fontSize = size.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp,
)

// ---------- Accueil ----------
/** season = épisodes de la saison : ceux qui suivent `ep` s'enchaînent automatiquement. */
fun AppVm.play(ctx: android.content.Context, item: Item, ep: Episode? = null, season: List<Episode> = emptyList()) =
    guard { startPlay(ctx, item, ep, season) }

private fun AppVm.startPlay(ctx: android.content.Context, item: Item, ep: Episode?, season: List<Episode>) {
    val x = api ?: return
    recordPlay(item)
    if (ep != null) {
        val next = season.dropWhile { it.id != ep.id }.ifEmpty { listOf(ep) }
        PlayerActivity.start(ctx, next.map {
            PlayItem(x.url(it), "${item.name} – ${it.title}", it.image ?: item.image, listOf("$pid|EP:${it.id}", "$pid|${item.key}"), it.id)
        })
    } else PlayerActivity.start(ctx, listOf(PlayItem(x.url(item), item.name, item.image,
        if (item.kind == Kind.LIVE) emptyList() else listOf("$pid|${item.key}"))), item.kind == Kind.LIVE)
}

fun AppVm.playReplay(ctx: android.content.Context, item: Item, p: Prog) = guard {
    val x = api ?: return@guard
    PlayerActivity.start(ctx, listOf(PlayItem(x.replayUrl(item, p), "${item.name} – ${p.title}", item.image)))
}

@Composable
fun HomeScreen(vm: AppVm) {
    val hidden = vm.hidden
    // « Ne plus me le proposer » : retiré des suggestions et des catégories de l'accueil (pas de Ma liste ni de l'historique)
    fun List<Item>.shown() = if (hidden.isEmpty()) this else filter { it.key !in hidden }
    val reco = remember(vm.movies, vm.series, vm.history.size, vm.favs.size, hidden) { vm.recommendations() }
    val because = remember(vm.movies, vm.series, vm.history.firstOrNull(), hidden) { vm.becauseYouWatched() }
    val ctx = LocalContext.current
    val tick = vm.resumeTick
    val watched = vm.watched().take(20)
    val cont = remember(watched, tick) { watched.mapNotNull { i -> vm.resumeOf(ctx, i)?.let { i to it.progress } } }
    val recentMovies = remember(vm.movies, hidden) { vm.movies.shown().sortedByDescending { it.added }.take(30) }
    val recentSeries = remember(vm.series, hidden) { vm.series.shown().sortedByDescending { it.added }.take(30) }
    val favs = vm.favItems()
    var settings by remember { mutableStateOf(false) }
    if (settings) SettingsDialog(vm) { settings = false }
    var open by rememberSaveable { mutableStateOf<String?>(null) } // catégorie ouverte : "m" (films) ou "s" (séries) + id
    val scroll = rememberLazyListState() // avant le return : on retrouve sa place en revenant
    open?.let { o ->
        val (cats, byCat) = if (o[0] == 'm') vm.movieCats to vm.moviesByCat else vm.seriesCats to vm.seriesByCat
        cats.firstOrNull { it.id == o.drop(1) }?.let { c ->
            CategoryScreen(vm, c.name, byCat[c.id].orEmpty()) { open = null }
            return
        }
    }
    LazyColumn(Modifier.fillMaxSize(), scroll) {
        item {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Logo(24); Spacer(Modifier.weight(1f))
                if (vm.conns.second > 0) ConnsChip(vm.conns.first, vm.conns.second)
                vm.profile?.let { Avatar(it, 30.dp, Modifier.padding(end = 6.dp).clickable { vm.selectProfile(null) }) }
                CastButton()
                IconButton(onClick = { settings = true }) { Icon(Icons.Filled.Settings, "Réglages") }
            }
        }
        if (reco.isNotEmpty()) item { HeroCarousel(vm, reco.take(8), if (vm.history.isEmpty()) "À la une" else "Recommandé pour vous") }
        if (vm.movies.isNotEmpty() || vm.series.isNotEmpty()) item { MoodSection(vm) { vm.detail = it } }
        if (cont.isNotEmpty()) item {
            val prog = cont.toMap()
            PosterRow("Continuer à regarder", cont.map { it.first }, { prog[it] }) { if (it.kind == Kind.MOVIE) vm.play(ctx, it) else vm.detail = it }
        }
        val past = watched.filter { w -> cont.none { it.first == w } }
        if (past.isNotEmpty()) item { PosterRow("Récemment regardés", past) { vm.detail = it } }
        if (favs.isNotEmpty()) item { PosterRow("Ma liste", favs) { vm.detail = it } }
        if (reco.size > 8) item { PosterRow("Sélectionnés pour vous", reco.drop(8)) { vm.detail = it } }
        because?.let { (src, list) -> item { PosterRow("Parce que vous avez regardé ${src.name}", list) { vm.detail = it } } }
        item { PosterRow("Films ajoutés récemment", recentMovies) { vm.detail = it } }
        item { PosterRow("Séries récentes", recentSeries) { vm.detail = it } }
        items(vm.movieCats.take(10), key = { "m" + it.id }) { c -> PosterRow(c.name, vm.moviesByCat[c.id].orEmpty().shown(), onTitleClick = { open = "m" + c.id }) { vm.detail = it } }
        items(vm.seriesCats.take(10), key = { "s" + it.id }) { c -> PosterRow(c.name, vm.seriesByCat[c.id].orEmpty().shown(), onTitleClick = { open = "s" + c.id }) { vm.detail = it } }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
fun HeroCarousel(vm: AppVm, list: List<Item>, label: String) {
    val ctx = LocalContext.current
    val pager = rememberPagerState { list.size }
    LaunchedEffect(pager, list, vm.resumeTick) {
        // Recale le carrousel si un défilement a été interrompu (écran verrouillé)
        if (pager.currentPageOffsetFraction != 0f && !pager.isScrollInProgress) pager.scrollToPage(pager.currentPage)
        while (true) {
            delay(6000)
            if (!pager.isScrollInProgress) pager.animateScrollToPage((pager.currentPage + 1) % list.size, animationSpec = tween(700))
        }
    }
    Box(Modifier.fillMaxWidth().height(480.dp)) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            val h = list[page]
            Box(Modifier.fillMaxSize().itemClick(h) { vm.detail = h }) {
                AsyncImage(thumb(h.image, 780), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Bg.copy(alpha = 0.85f), Bg))))
                Column(Modifier.align(Alignment.BottomCenter).padding(16.dp, 0.dp, 16.dp, 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label.uppercase(), color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text(h.name, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(if (h.kind == Kind.MOVIE) "Film" else "Série", h.rating.ifBlank { null }?.let { "★ $it" }).joinToString(" · "),
                        color = Color.LightGray, fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { if (h.kind == Kind.MOVIE) vm.play(ctx, h) else vm.detail = h },
                            colors = ButtonDefaults.buttonColors(Color.White, Color.Black), shape = RoundedCornerShape(6.dp)) {
                            Icon(Icons.Filled.PlayArrow, null); Text("Lecture", fontWeight = FontWeight.Bold)
                        }
                        FilledTonalButton(onClick = { vm.detail = h }, shape = RoundedCornerShape(6.dp)) {
                            Icon(Icons.Filled.Info, null); Spacer(Modifier.width(4.dp)); Text("Infos")
                        }
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(list.size) { i ->
                val sel = i == pager.currentPage
                Box(Modifier.height(4.dp).width(if (sel) 18.dp else 6.dp).clip(RoundedCornerShape(2.dp))
                    .background(if (sel) Gold else Color.Gray.copy(alpha = 0.6f)))
            }
        }
    }
}

@Composable
fun PosterRow(title: String, items: List<Item>, progress: (Item) -> Float? = { null }, onTitleClick: (() -> Unit)? = null, onClick: (Item) -> Unit) {
    if (items.isEmpty()) return
    Column(Modifier.padding(top = 14.dp)) {
        Row(Modifier.fillMaxWidth().then(if (onTitleClick != null) Modifier.clickable(onClick = onTitleClick) else Modifier).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f, false), fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (onTitleClick != null) Icon(Icons.Filled.ChevronRight, "Tout voir", tint = Color.Gray)
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { it.key }) { Poster(it, Modifier.width(112.dp), progress(it)) { onClick(it) } }
        }
    }
}

@Composable
fun Poster(item: Item, modifier: Modifier = Modifier, progress: Float? = null, onClick: () -> Unit) {
    var state by remember(item.key) { mutableIntStateOf(if (item.image == null) 2 else 0) } // 0 chargement, 1 ok, 2 erreur
    Box(modifier.tvFocus().aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)).background(Card).itemClick(item, onClick)) {
        when (state) {
            0 -> LoadingLogo(Modifier.fillMaxSize())
            2 -> Text(item.name, Modifier.align(Alignment.Center).padding(8.dp), fontSize = 12.sp, textAlign = TextAlign.Center, color = Color.LightGray)
        }
        if (item.image != null) AsyncImage(
            thumb(item.image, 342), item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
            onSuccess = { state = 1 }, onError = { state = 2 },
        )
        progress?.let {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(0x99000000))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(it.coerceIn(0f, 1f)).background(Accent))
            }
        }
    }
}

/** Navigation à la télécommande (Android TV) : contour + léger zoom sur l'élément sélectionné. */
fun Modifier.tvFocus(shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(6.dp)): Modifier = composed {
    var f by remember { mutableStateOf(false) }
    this.onFocusChanged { f = it.isFocused }.scale(if (f) 1.06f else 1f).border(if (f) 3.dp else 0.dp, if (f) Color.White else Color.Transparent, shape)
}

fun openUrl(ctx: android.content.Context, url: String) = runCatching {
    ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
}

/** Les affiches TMDB arrivent en taille originale (plusieurs Mo) : on demande une version réduite. */
fun thumb(url: String?, w: Int): String? = url?.replace("/t/p/original/", "/t/p/w$w/")

/** Placeholder animé : reflet qui balaie + monogramme Cinéo qui pulse. */
@Composable
fun LoadingLogo(modifier: Modifier = Modifier) {
    val tr = rememberInfiniteTransition(label = "load")
    val x by tr.animateFloat(-1f, 2f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "x")
    val a by tr.animateFloat(0.35f, 0.9f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
    Box(modifier.drawBehind {
        val w = size.width
        drawRect(Brush.linearGradient(
            listOf(Card, Color(0xFF2A2735), Card),
            start = androidx.compose.ui.geometry.Offset(w * x - w * 0.5f, 0f),
            end = androidx.compose.ui.geometry.Offset(w * x + w * 0.5f, size.height),
        ))
    }, contentAlignment = Alignment.Center) {
        Text("C", Modifier.graphicsLayer { alpha = a; scaleX = 0.9f + a * 0.15f; scaleY = 0.9f + a * 0.15f },
            color = Gold, fontSize = 34.sp, fontWeight = FontWeight.Black)
    }
}

// ---------- Films / Séries ----------
@Composable
fun CatalogScreen(vm: AppVm, title: String, cats: List<Category>, byCat: Map<String, List<Item>>) {
    var open by rememberSaveable(title) { mutableStateOf<String?>(null) }
    val scroll = rememberLazyListState() // avant le return : on retrouve sa place en revenant
    cats.firstOrNull { it.id == open }?.let { c ->
        CategoryScreen(vm, c.name, byCat[c.id].orEmpty()) { open = null }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), scroll) {
        item { Text(title, Modifier.statusBarsPadding().padding(16.dp, 12.dp), fontSize = 26.sp, fontWeight = FontWeight.Bold) }
        items(cats, key = { it.id }) { c -> PosterRow(c.name, byCat[c.id].orEmpty(), onTitleClick = { open = c.id }) { vm.detail = it } }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

/** Tous les titres d'une catégorie, en grille (ouvert depuis l'Accueil, Films ou Séries). */
@Composable
fun CategoryScreen(vm: AppVm, title: String, list: List<Item>, onBack: () -> Unit) {
    BackHandler(vm.detail == null, onBack)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        PosterGrid(list) { vm.detail = it }
    }
}

// ---------- Direct ----------
@Composable
fun LiveScreen(vm: AppVm) {
    var cat by rememberSaveable { mutableStateOf(vm.liveCats.firstOrNull()?.id) }
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp, 12.dp, 8.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("TV en direct", Modifier.weight(1f), fontSize = 26.sp, fontWeight = FontWeight.Bold)
            CastButton()
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(vm.liveCats, key = { it.id }) { c ->
                FilterChip(selected = c.id == cat, onClick = { cat = c.id }, label = { Text(c.name) })
            }
        }
        Text("Appui long sur une chaîne : guide TV et replay", Modifier.padding(16.dp, 8.dp, 16.dp, 0.dp), fontSize = 11.sp, color = Color.Gray)
        ChannelGrid(vm, vm.liveByCat[cat].orEmpty()) { ch -> vm.play(ctx, ch) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChannelGrid(vm: AppVm, list: List<Item>, onClick: (Item) -> Unit) {
    var sheet by remember { mutableStateOf<Item?>(null) }
    LazyVerticalGrid(GridCells.Adaptive(150.dp), contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.key }) { ch ->
            LaunchedEffect(ch.id) { vm.loadNow(ch) }
            val now = vm.nowEpg[ch.id]?.firstOrNull { it.isNow }
            Column(Modifier.tvFocus(RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp)).background(Card)
                .combinedClickable(onClick = { onClick(ch) }, onLongClick = { sheet = ch }).padding(8.dp)) {
                AsyncImage(ch.image, null, Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentScale = ContentScale.Fit)
                Text(ch.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                if (now != null) {
                    Text(now.title, fontSize = 11.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    LinearProgressIndicator({ now.progress }, Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp))
                }
                if (ch.archive) Text("Replay", fontSize = 10.sp, color = Gold)
            }
        }
    }
    sheet?.let { ChannelSheet(vm, it) { sheet = null } }
}

/** Guide du jour d'une chaîne ; les programmes passés sont rejouables si la chaîne a le replay. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelSheet(vm: AppVm, ch: Item, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var progs by remember(ch.id) { mutableStateOf<List<Prog>?>(null) }
    LaunchedEffect(ch.id) { progs = runCatching { vm.api!!.epg(ch, true) }.getOrDefault(emptyList()) }
    val fmt = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale.FRANCE) }
    val nowS = System.currentTimeMillis() / 1000
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Card) {
        Text(ch.name, Modifier.padding(16.dp, 0.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Button(onClick = { onDismiss(); vm.play(ctx, ch) }, Modifier.padding(16.dp).fillMaxWidth()) {
            Icon(Icons.Filled.PlayArrow, null); Text("Regarder en direct")
        }
        val list = progs
        when {
            list == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
            list.isEmpty() -> Text("Pas de guide TV pour cette chaîne", Modifier.padding(16.dp), color = Color.Gray)
            else -> {
                val state = rememberLazyListState(list.indexOfFirst { it.end > nowS }.coerceAtLeast(0))
                LazyColumn(state = state, modifier = Modifier.heightIn(max = 480.dp)) {
                    items(list) { p ->
                        val past = p.end <= nowS
                        val canReplay = past && ch.archive
                        Row(Modifier.fillMaxWidth().then(if (canReplay) Modifier.clickable { onDismiss(); vm.playReplay(ctx, ch, p) } else Modifier)
                            .background(if (p.isNow) Accent.copy(alpha = 0.15f) else Color.Transparent).padding(16.dp, 10.dp)) {
                            Text(fmt.format(java.util.Date(p.start * 1000)), Modifier.width(52.dp), color = if (p.isNow) Gold else Color.Gray, fontSize = 13.sp)
                            Column(Modifier.weight(1f)) {
                                Text(p.title, fontWeight = if (p.isNow) FontWeight.Bold else FontWeight.Normal, fontSize = 14.sp,
                                    color = if (past && !canReplay) Color.Gray else Color.White)
                                if (p.desc.isNotBlank()) Text(p.desc, fontSize = 12.sp, color = Color.Gray, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            if (canReplay) Icon(Icons.Filled.Replay, "Revoir", tint = Gold)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(16.dp))
    }
}

// ---------- Recherche ----------
/** Calcul lourd hors du fil principal, sur une vue figée de l'état Compose (sans risque de modification en cours de lecture). */
suspend fun <T> background(block: () -> T): T = withContext(Dispatchers.Default) {
    val s = Snapshot.takeSnapshot()
    try { s.enter(block) } finally { s.dispose() }
}

/** Minuscules, sans accents ni ponctuation : « Été-2024 » -> « ete 2024 ». */
fun norm(t: String) = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "").lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

/** Tous les mots de la requête présents dans le texte, dans n'importe quel ordre. */
private val normCache = java.util.concurrent.ConcurrentHashMap<String, String>()
fun matches(words: List<String>, text: String) = words.isEmpty() || normCache.getOrPut(text) { norm(text) }.let { n -> words.all { it in n } }

@Composable
fun PosterGrid(list: List<Item>, live: List<Item> = emptyList(), onLive: (Item) -> Unit = {}, onClick: (Item) -> Unit) {
    LazyVerticalGrid(GridCells.Adaptive(108.dp), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list, key = { it.key }) { Poster(it) { onClick(it) } }
        items(live, key = { it.key }) { ch ->
            Column(Modifier.clip(RoundedCornerShape(6.dp)).background(Card).clickable { onLive(ch) }.padding(6.dp)) {
                AsyncImage(ch.image, null, Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentScale = ContentScale.Fit)
                Text(ch.name, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun SearchScreen(vm: AppVm) {
    var q by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf<Kind?>(null) } // null = films + séries
    var cat by rememberSaveable { mutableStateOf<String?>(null) } // "KIND:id"
    val ctx = LocalContext.current
    val words = remember(q) { norm(q).split(" ").filter { it.isNotEmpty() } }
    val cats = remember(kind, vm.movieCats, vm.seriesCats, vm.liveCats) {
        when (kind) {
            Kind.MOVIE -> vm.movieCats.map { Kind.MOVIE to it }
            Kind.SERIES -> vm.seriesCats.map { Kind.SERIES to it }
            Kind.LIVE -> vm.liveCats.map { Kind.LIVE to it }
            null -> vm.movieCats.map { Kind.MOVIE to it } + vm.seriesCats.map { Kind.SERIES to it }
        }
    }
    // Catégories correspondant à la recherche en tête de liste
    val shownCats = remember(cats, words) { cats.filter { matches(words, it.second.name) } + cats.filterNot { matches(words, it.second.name) } }
    // Filtrer des dizaines de milliers de titres prend du temps : fait en arrière-plan, après une courte pause dans la frappe,
    // pour que le texte saisi s'affiche immédiatement (les résultats précédents restent affichés en attendant)
    val found by produceState(emptyList<Item>() to emptyList<Item>(), words, kind, cat, cats, vm.movies, vm.series, vm.live) {
        if (words.isNotEmpty()) delay(150)
        val job = coroutineContext.job // la frappe suivante annule ce calcul : on l'arrête sans attendre la fin
        value = background {
            val src = when (kind) { Kind.MOVIE -> vm.movies; Kind.SERIES -> vm.series; Kind.LIVE -> vm.live; null -> vm.movies + vm.series }
            val inCat = cat?.let { c -> src.filter { "${it.kind}:${it.categoryId}" == c } } ?: src
            val hits = inCat.filter { job.ensureActive(); matches(words, it.name) }
            // Sans filtre de catégorie, on ajoute les titres des catégories qui correspondent
            val extra = if (cat == null && words.isNotEmpty() && hits.size < 300) {
                val keys = cats.filter { matches(words, it.second.name) }.map { "${it.first}:${it.second.id}" }.toSet()
                inCat.filter { "${it.kind}:${it.categoryId}" in keys }
            } else emptyList()
            val res = (hits + extra).distinctBy { it.key }.let { if (words.isEmpty() && cat == null) it.sortedByDescending { i -> i.added } else it }
            // En mode « Tout », les chaînes correspondant à la recherche suivent les films/séries
            val resLive = if (kind != null || cat != null || words.isEmpty()) emptyList()
                else vm.live.filter { job.ensureActive(); matches(words, it.name) }.take(100)
            res to resLive
        }
    }
    val (res, resLive) = found
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(16.dp, 16.dp, 16.dp, 8.dp), singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) }, placeholder = { Text("Films, séries, chaînes, catégories…") },
            trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Filled.Close, "Effacer") } })
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(null to "Tout", Kind.MOVIE to "Films", Kind.SERIES to "Séries", Kind.LIVE to "TV")) { (k, l) ->
                FilterChip(selected = kind == k, onClick = { kind = k; cat = null }, label = { Text(l) })
            }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shownCats, key = { "${it.first}:${it.second.id}" }) { (k, c) ->
                val id = "$k:${c.id}"
                FilterChip(selected = cat == id, onClick = { cat = if (cat == id) null else id }, label = { Text(c.name) })
            }
        }
        if (kind == Kind.LIVE) ChannelGrid(vm, res) { ch -> vm.play(ctx, ch) }
        else PosterGrid(res, resLive, { ch -> vm.play(ctx, ch) }) { vm.detail = it }
    }
}

// ---------- Fiche ----------
@Composable
fun DetailScreen(vm: AppVm, item: Item) {
    val ctx = LocalContext.current
    var info by remember(item.key) { mutableStateOf<Info?>(null) }
    var season by remember(item.key) { mutableStateOf<Int?>(null) }
    LaunchedEffect(item.key) {
        info = runCatching { if (item.kind == Kind.SERIES) vm.api!!.seriesInfo(item.id) else vm.api!!.vodInfo(item.id) }
            .getOrElse { Info(null, null, "") }
        season = info?.episodes?.keys?.firstOrNull()
    }
    val fav = item.key in vm.favs
    LazyColumn(Modifier.fillMaxSize().background(Bg)) {
        item {
            Box(Modifier.fillMaxWidth().height(300.dp)) {
                AsyncImage(thumb(info?.backdrop ?: item.image, 780), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x66000000), Color.Transparent, Bg))))
                IconButton(onClick = { vm.detail = null }, Modifier.statusBarsPadding().padding(4.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour")
                }
                CastButton(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(4.dp))
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(item.name, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                val meta = listOfNotNull(info?.meta?.ifBlank { null }, item.rating.ifBlank { null }?.let { "★ $it" }).joinToString(" · ")
                if (meta.isNotBlank()) Text(meta, color = Color.Gray, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(14.dp))
                val res = remember(item.key, vm.resumeTick) { vm.resumeOf(ctx, item) }
                val resEp = res?.let { r -> info?.episodes?.values?.flatten()?.firstOrNull { it.id == r.ep } }
                if (item.kind == Kind.MOVIE || resEp != null) {
                    Button(onClick = { vm.play(ctx, item, resEp) },
                        Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(Color.White, Color.Black)) {
                        Icon(Icons.Filled.PlayArrow, null)
                        Text(when {
                            resEp != null -> "Reprendre S${resEp.season} E${resEp.num}"
                            res != null -> "Reprendre"
                            else -> "Lecture"
                        }, fontWeight = FontWeight.Bold)
                    }
                    res?.let { LinearProgressIndicator({ it.progress }, Modifier.fillMaxWidth().padding(top = 6.dp)) }
                    Spacer(Modifier.height(8.dp))
                }
                FilledTonalButton(onClick = { vm.toggleFav(item) }, Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(6.dp)) {
                    Icon(if (fav) Icons.Filled.Check else Icons.Filled.Add, null); Spacer(Modifier.width(6.dp))
                    Text(if (fav) "Dans ma liste" else "Ma liste")
                }
                info?.plot?.let { Text(it, Modifier.padding(top = 14.dp), fontSize = 14.sp, color = Color(0xFFDDDDDD)) }
                info?.let { inf ->
                    if (inf.director.isNotBlank()) Text("Réalisation : ${inf.director}", Modifier.padding(top = 10.dp), fontSize = 13.sp, color = Color.Gray)
                    if (inf.cast.isNotBlank()) Text("Avec : ${inf.cast}", Modifier.padding(top = 4.dp), fontSize = 13.sp, color = Color.Gray, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (inf.trailer.isNotBlank()) OutlinedButton(onClick = { openUrl(ctx, "https://www.youtube.com/watch?v=${inf.trailer}") }) {
                            Icon(Icons.Filled.Movie, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Bande-annonce")
                        }
                        OutlinedButton(onClick = {
                            openUrl(ctx, "https://www.imdb.com/find/?q=" + java.net.URLEncoder.encode(item.name, "UTF-8"))
                        }) { Text("IMDb", color = Gold, fontWeight = FontWeight.Black) }
                    }
                }
                if (info == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 14.dp))
            }
        }
        val eps = info?.episodes.orEmpty()
        if (eps.isNotEmpty()) {
            item {
                LazyRow(contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(eps.keys.toList()) { s -> FilterChip(selected = s == season, onClick = { season = s }, label = { Text("Saison $s") }) }
                }
            }
            items(eps[season].orEmpty(), key = { it.id }) { e ->
                Row(Modifier.fillMaxWidth().tvFocus(RoundedCornerShape(4.dp)).clickable { vm.play(ctx, item, e, eps[season].orEmpty()) }.padding(16.dp, 8.dp)) {
                    Box(Modifier.width(130.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(4.dp)).background(Card), Alignment.Center) {
                        AsyncImage(e.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Icon(Icons.Filled.PlayCircleOutline, null, tint = Color.White)
                    }
                    Column(Modifier.padding(start = 12.dp)) {
                        val t = e.title.replace(Regex("^.*?S\\d+\\s*E\\d+\\s*-?\\s*"), "").ifBlank { "Épisode ${e.num}" }
                        Text("${e.num}. $t", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        e.plot?.let { Text(it, fontSize = 12.sp, color = Color.Gray, maxLines = 3, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
        item { Spacer(Modifier.navigationBarsPadding().height(24.dp)) }
    }
}
