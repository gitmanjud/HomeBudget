@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.pockets.budget.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.clickable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockets.budget.AppColor
import com.pockets.budget.Pocket
import com.pockets.budget.R
import com.pockets.budget.rupees
import com.pockets.budget.tr

// ---------- Theme ----------

class Hue(val solid: Color, val soft: Color, val ink: Color)

class Palette(
    val ground: Color, val card: Color, val line: Color, val track: Color,
    val ink: Color, val muted: Color, val accent: Color, val accentInk: Color, val accentSoft: Color, val onAccent: Color,
    /** Light to full colour, for headers and buttons; the Home card; and the page behind everything. */
    val brush: Brush, val hero: Brush, val page: Brush,
    val warnSoft: Color, val warnInk: Color, val over: Color,
    val hues: List<Hue>,
    /** Money coming in. */
    val good: Color = Color(0xFF1F7A45), val goodSoft: Color = Color(0xFFE3F5E9),
)

private fun hue(solid: Long, soft: Long, ink: Long) = Hue(Color(solid), Color(soft), Color(ink))

// Hue order is checked for colour-blind separation between neighbours; keep it when adding colours.
private val Hues = listOf(
    hue(0xFFD6336C, 0xFFFFE3EC, 0xFFA61E4D), hue(0xFFD9730D, 0xFFFFEBD6, 0xFF8A4300),
    hue(0xFF7C4DDB, 0xFFEFE7FD, 0xFF5A31AE), hue(0xFF8A6A00, 0xFFF8EFCF, 0xFF6A5100),
    hue(0xFF1F6FC4, 0xFFE0EDFA, 0xFF15538F), hue(0xFF0E8A7D, 0xFFDCF3F0, 0xFF0A655C),
)

private val Pink = Palette(
    ground = Color(0xFFFFF5F8), card = Color.White, line = Color(0xFFF6D9E3), track = Color(0xFFFBE3EB),
    ink = Color(0xFF3B1F2B), muted = Color(0xFF7D5A68),
    accent = Color(0xFFD6336C), accentInk = Color(0xFFA61E4D), accentSoft = Color(0xFFFFE3EC), onAccent = Color.White,
    brush = Brush.linearGradient(listOf(Color(0xFFFF7EB3), Color(0xFFD6336C))),
    hero = Brush.linearGradient(listOf(Color(0xFFFF7EB3), Color(0xFFE64C8A), Color(0xFFC2185B))),
    page = Brush.verticalGradient(listOf(Color(0xFFFFEEF5), Color(0xFFFFF8FB), Color.White)),
    warnSoft = Color(0xFFFFEBD6), warnInk = Color(0xFF8A4300), over = Color(0xFFB42318),
    hues = Hues,
)

/** The other colours: everything is mixed from the main colour, its dark text shade and its soft background. */
private fun palette(color: AppColor, inkOn: Long, softBack: Long): Palette {
    val accent = Color(color.argb)
    val dark = Color(inkOn)
    val soft = Color(softBack)
    val light = lerp(accent, Color.White, 0.3f)
    return Palette(
        ground = lerp(Color.White, soft, 0.4f), card = Color.White, line = lerp(soft, accent, 0.1f), track = lerp(soft, accent, 0.04f),
        ink = lerp(Color(0xFF1C1C22), dark, 0.25f), muted = lerp(Color(0xFF66666F), dark, 0.2f),
        accent = accent, accentInk = dark, accentSoft = soft, onAccent = Color.White,
        brush = Brush.linearGradient(listOf(light, accent)),
        hero = Brush.linearGradient(listOf(light, accent, dark)),
        page = Brush.verticalGradient(listOf(lerp(Color.White, soft, 0.7f), lerp(Color.White, soft, 0.25f), Color.White)),
        warnSoft = Pink.warnSoft, warnInk = Pink.warnInk, over = Pink.over, hues = Hues,
    )
}

private val Palettes: Map<AppColor, Palette> = AppColor.entries.associateWith {
    when (it) {
        AppColor.PINK -> Pink
        AppColor.PURPLE -> palette(it, 0xFF5A31AE, 0xFFEFE7FD)
        AppColor.BLUE -> palette(it, 0xFF15538F, 0xFFE0EDFA)
        AppColor.TEAL -> palette(it, 0xFF0A5A52, 0xFFDCF3F0)
        AppColor.ORANGE -> palette(it, 0xFF8A3A05, 0xFFFFEBD6)
        AppColor.GREY -> palette(it, 0xFF364253, 0xFFE7ECF2)
    }
}
private val LocalPalette = staticCompositionLocalOf { Pink }
val C: Palette @Composable @ReadOnlyComposable get() = LocalPalette.current

@Composable @ReadOnlyComposable
fun hueOf(p: Pocket): Hue = C.hues[p.color.mod(C.hues.size)]

private fun face(weight: Int) = Font(
    R.font.noto_sans, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(100f)),
)
private val Noto = FontFamily(face(400), face(500), face(600), face(700), face(800))

@Composable
fun PocketsTheme(color: AppColor, content: @Composable () -> Unit) = CompositionLocalProvider(LocalPalette provides Palettes.getValue(color)) {
    val p = C
    val base = lightColorScheme()
    val scheme = base.copy(
        primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accentSoft, onPrimaryContainer = p.accentInk,
        secondaryContainer = p.accentSoft, onSecondaryContainer = p.accentInk,
        background = p.ground, onBackground = p.ink, surface = p.ground, onSurface = p.ink,
        surfaceVariant = p.track, onSurfaceVariant = p.muted, outline = p.muted, outlineVariant = p.line,
        surfaceContainer = p.card, surfaceContainerHigh = p.card, surfaceContainerLow = p.card,
        surfaceContainerHighest = p.track, surfaceTint = p.card,
    )
    val t = Typography()
    fun TextStyle.noto() = copy(fontFamily = Noto)
    MaterialTheme(
            colorScheme = scheme,
            typography = Typography(
                headlineLarge = t.headlineLarge.noto(), headlineSmall = t.headlineSmall.noto(),
                titleLarge = t.titleLarge.noto(), titleMedium = t.titleMedium.noto(), titleSmall = t.titleSmall.noto(),
                bodyLarge = t.bodyLarge.noto(), bodyMedium = t.bodyMedium.noto(), bodySmall = t.bodySmall.noto(),
                labelLarge = t.labelLarge.noto(), labelMedium = t.labelMedium.noto(), labelSmall = t.labelSmall.noto(),
            ),
        ) {
            Surface(Modifier.fillMaxSize(), color = p.ground, contentColor = p.ink, content = content)
    }
}

// ---------- Text ----------

@Composable
fun T(
    text: String, size: TextUnit = 14.sp, weight: Int = 400, color: Color = Color.Unspecified,
    modifier: Modifier = Modifier, align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, tabular: Boolean = false,
) = Text(
    tr(text), modifier, color = color, textAlign = align, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    style = TextStyle(
        fontFamily = Noto, fontSize = size, fontWeight = FontWeight(weight), lineHeight = size * 1.35f,
        fontFeatureSettings = if (tabular) "tnum" else null,
    ),
)

@Composable
fun Title(text: String, modifier: Modifier = Modifier) = T(text, 22.sp, 700, modifier = modifier.semantics { heading() }, maxLines = 1)

@Composable
fun Section(text: String, modifier: Modifier = Modifier) = T(text, 16.sp, 700, modifier = modifier.semantics { heading() })

// ---------- Motion ----------

/** 0 -> 1 once when first shown; charts scale by it. */
@Composable
fun entrance(key: Any? = Unit, millis: Int = 800): Float {
    val a = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { a.animateTo(1f, tween(millis, easing = FastOutSlowInEasing)) }
    return a.value
}

/** Moves smoothly to each new value, starting from zero. */
@Composable
fun glide(target: Float, millis: Int = 800): Float {
    val a = remember { Animatable(0f) }
    LaunchedEffect(target) { a.animateTo(target, tween(millis, easing = FastOutSlowInEasing)) }
    return a.value
}

@Composable
fun countUp(target: Long): String {
    val range = remember { longArrayOf(0L, target) }
    val a = remember { Animatable(0f) }
    LaunchedEffect(target) {
        if (range[1] != target) { range[0] = range[1]; range[1] = target; a.snapTo(0f) }
        a.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }
    return rupees(if (a.value >= 1f) target else range[0] + ((range[1] - range[0]) * a.value).toLong())
}

// ---------- Surfaces and controls ----------

// ---------- Colour ----------

val AccentBrush: Brush @Composable @ReadOnlyComposable get() = C.brush
val GreenBrush = Brush.linearGradient(listOf(Color(0xFF4CC47A), Color(0xFF1F7A45)))
val HeroBrush: Brush @Composable @ReadOnlyComposable get() = C.hero
val PageBrush: Brush @Composable @ReadOnlyComposable get() = C.page

/** Light to full colour, for headers and round buttons. */
fun Hue.brush() = Brush.linearGradient(listOf(lerp(solid, Color.White, 0.38f), solid))

/** A soft glow in the main colour under cards and buttons. */
@Composable @ReadOnlyComposable
fun Modifier.soft(shape: Shape, elevation: Dp = 6.dp, glow: Color = C.accent) =
    shadow(elevation, shape, clip = false, ambientColor = glow.copy(alpha = 0.25f), spotColor = glow.copy(alpha = 0.3f))

// ---------- Surfaces and controls ----------

@Composable
fun Panel(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.fillMaxWidth().soft(shape, 5.dp).clip(shape).background(C.card).padding(padding),
        content = content,
    )
}

@Composable
fun BigButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, color: Color = C.accent, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val green = color == C.good
    Box(
        modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (enabled) Modifier.soft(shape, 8.dp, if (green) C.good else C.accent) else Modifier).clip(shape)
            .then(if (enabled) Modifier.background(if (green) GreenBrush else AccentBrush) else Modifier.background(C.track))
            .clickable(enabled, role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) { T(text, 17.sp, 800, if (enabled) Color.White else C.muted, maxLines = 1) }
}

/** A round icon button: white with a glow, or see-through white on a coloured header. */
@Composable
fun CircleButton(icon: ImageVector, name: String, onHeader: Boolean = false, tint: Color? = null, onClick: () -> Unit) = Box(
    Modifier.size(42.dp).then(if (onHeader) Modifier else Modifier.soft(CircleShape, 4.dp)).clip(CircleShape)
        .background(if (onHeader) Color.White.copy(alpha = 0.25f) else C.card)
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = tr(name) },
    Alignment.Center,
) { Icon(icon, null, Modifier.size(24.dp), tint = tint ?: if (onHeader) Color.White else C.accentInk) }

/** The coloured top of a screen, with rounded bottom corners and a soft bubble. */
@Composable
fun ColorHeader(brush: Brush, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)).background(brush)
        .drawBehind {
            drawCircle(Color.White.copy(alpha = 0.13f), size.width * 0.3f, Offset(size.width * 0.93f, size.height * 0.08f))
            drawCircle(Color.White.copy(alpha = 0.08f), size.width * 0.16f, Offset(size.width * 0.04f, size.height * 0.98f))
        }
        .padding(bottom = 24.dp),
    content = content,
)

/** A big round + or - with a white rim and a label, sitting half over a coloured header. */
@Composable
fun RoundAction(icon: ImageVector, label: String, brush: Brush, glow: Color, onClick: () -> Unit) = Column(
    Modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick).padding(4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Box(
        Modifier.size(70.dp).soft(CircleShape, 10.dp, glow).background(Color.White, CircleShape).padding(4.dp).background(brush, CircleShape),
        Alignment.Center,
    ) { Icon(icon, null, Modifier.size(34.dp), tint = Color.White) }
    T(label, 14.sp, 700, modifier = Modifier.padding(top = 4.dp), maxLines = 1)
}

/** A small white pill, in the main colour when [on]. */
@Composable
fun SmallChip(text: String, icon: ImageVector? = null, on: Boolean = false, name: String? = null, onClick: () -> Unit) {
    val shape = CircleShape
    Row(
        Modifier.heightIn(min = 40.dp).soft(shape, 3.dp).clip(shape).background(if (on) C.accentSoft else C.card)
            .clickable(role = Role.Button, onClick = onClick).then(if (name != null) Modifier.semantics { contentDescription = tr(name) } else Modifier)
            .padding(horizontal = 14.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = C.accent)
        if (text.isNotEmpty()) T(text, 14.sp, 600, if (on) C.accentInk else C.ink, maxLines = 1)
    }
}

/** A pocket or box to choose, as its round picture. */
@Composable
fun PocketPick(p: Pocket, on: Boolean, onClick: () -> Unit) {
    val hue = hueOf(p)
    Column(
        Modifier.width(78.dp).clip(RoundedCornerShape(16.dp)).selectable(on, role = Role.RadioButton, onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(62.dp).then(if (on) Modifier.soft(CircleShape, 8.dp, hue.solid) else Modifier)
                .background(if (on) hue.solid else hue.soft, CircleShape).padding(5.dp).background(lerp(hue.soft, Color.White, 0.3f), CircleShape),
            Alignment.Center,
        ) { PocketArt(p.icon, hue, 32.dp) }
        T(p.name, 12.sp, if (on) 700 else 500, if (on) hue.ink else C.muted, Modifier.padding(top = 4.dp), maxLines = 1)
    }
}

@Composable
fun SoftButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) = OutlinedButton(
    onClick, modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, C.line),
    colors = ButtonDefaults.outlinedButtonColors(containerColor = C.card, contentColor = C.ink),
    contentPadding = PaddingValues(horizontal = 12.dp),
) {
    if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint = C.accent); Spacer(Modifier.width(8.dp)) }
    T(text, 14.sp, 600, maxLines = 1)
}

@Composable
fun PinkButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Button(
    onClick, modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp),
    colors = ButtonDefaults.buttonColors(C.accentSoft, C.accentInk), contentPadding = PaddingValues(horizontal = 20.dp),
) { T(text, 15.sp, 700, maxLines = 1) }

@Composable
fun ToneButton(text: String, back: Color, ink: Color, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) = Button(
    onClick, modifier.heightIn(min = 54.dp), shape = RoundedCornerShape(18.dp),
    colors = ButtonDefaults.buttonColors(back, ink), contentPadding = PaddingValues(horizontal = 10.dp),
) {
    if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)) }
    T(text, 16.sp, 700, maxLines = 1)
}

@Composable
fun Choice(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 44.dp).clip(CircleShape).background(if (selected) C.accent else C.card)
            .border(1.dp, if (selected) C.accent else C.line, CircleShape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        Alignment.Center,
    ) { T(text, 14.sp, if (selected) 700 else 500, if (selected) C.onAccent else C.ink, maxLines = 1) }
}

@Composable
fun TopBar(title: String, close: Boolean = false, onHeader: Boolean = false, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        CircleButton(if (close) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.KeyboardArrowLeft, if (close) "Close" else "Back", onHeader, onClick = onBack)
        T(title, 22.sp, 700, if (onHeader) Color.White else C.ink, Modifier.weight(1f).semantics { heading() }, maxLines = 1)
        trailing()
    }
}

/** Pictures for pockets and savings boxes. Keys are saved, so never rename one. */
val PocketIcons: Map<String, ImageVector> = linkedMapOf(
    "cart" to Icons.Rounded.ShoppingCart, "shield" to Icons.Rounded.HealthAndSafety, "heart" to Icons.Rounded.Favorite,
    "bill" to Icons.Rounded.Receipt, "kids" to Icons.Rounded.ChildCare, "travel" to Icons.Rounded.DirectionsBus,
    "food" to Icons.Rounded.Restaurant, "home" to Icons.Rounded.Home, "school" to Icons.Rounded.School,
    "gift" to Icons.Rounded.CardGiftcard,
    "milk" to Icons.Rounded.LocalDrink, "coffee" to Icons.Rounded.LocalCafe, "fuel" to Icons.Rounded.LocalGasStation,
    "car" to Icons.Rounded.DirectionsCar, "bike" to Icons.Rounded.TwoWheeler, "medical" to Icons.Rounded.LocalHospital,
    "pills" to Icons.Rounded.Medication, "power" to Icons.Rounded.Bolt, "water" to Icons.Rounded.WaterDrop,
    "phone" to Icons.Rounded.PhoneAndroid, "wifi" to Icons.Rounded.Wifi, "tv" to Icons.Rounded.Tv,
    "clothes" to Icons.Rounded.Checkroom, "bag" to Icons.Rounded.ShoppingBag, "beauty" to Icons.Rounded.Spa,
    "gym" to Icons.Rounded.FitnessCenter, "movie" to Icons.Rounded.Movie, "party" to Icons.Rounded.Celebration,
    "temple" to Icons.Rounded.TempleHindu, "pets" to Icons.Rounded.Pets, "baby" to Icons.Rounded.ChildFriendly,
    "laundry" to Icons.Rounded.LocalLaundryService, "repair" to Icons.Rounded.Build, "flight" to Icons.Rounded.Flight,
    "piggy" to Icons.Rounded.Savings, "gold" to Icons.Rounded.Diamond, "stocks" to Icons.AutoMirrored.Rounded.TrendingUp,
    "bank" to Icons.Rounded.AccountBalance, "wallet" to Icons.Rounded.AccountBalanceWallet,
    "farm" to Icons.Rounded.Agriculture, "plant" to Icons.Rounded.Grass, "wedding" to Icons.Rounded.Diversity1, "person" to Icons.Rounded.Person,
)

private val Art = mapOf("cart" to R.drawable.art_basket, "shield" to R.drawable.art_aid, "heart" to R.drawable.art_bag)

/** The drawn picture for a pocket, or a plain symbol for kinds without one. */
@Composable
fun PocketArt(icon: String, hue: Hue, size: Dp) {
    val art = Art[icon]
    if (art != null) Image(painterResource(art), null, Modifier.size(size))
    else Icon(PocketIcons[icon] ?: Icons.Rounded.Wallet, null, Modifier.size(size * 0.9f), tint = hue.solid)
}

@Composable
fun PocketBadge(p: Pocket, size: Dp = 42.dp) {
    Box(Modifier.size(size).background(hueOf(p).soft, CircleShape), Alignment.Center) { PocketArt(p.icon, hueOf(p), size * 0.6f) }
}

/** A round pocket. The ring shrinks as the money is spent. */
@Composable
fun PocketRound(p: Pocket, left: Float, size: Dp = 118.dp) {
    val hue = hueOf(p)
    val f = glide(left.coerceIn(0f, 1f), 1000)
    Box(Modifier.size(size), Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(5.dp)) {
            val w = 8.dp.toPx()
            drawCircle(hue.soft, this.size.minDimension / 2 - 9.dp.toPx())
            drawArc(hue.soft, 0f, 360f, false, style = Stroke(w))
            if (f > 0.002f) drawArc(hue.solid, -90f, 360f * f, false, style = Stroke(w, cap = StrokeCap.Round))
        }
        PocketArt(p.icon, hue, size * 0.54f)
    }
}

/** The pocket ring in white, for coloured headers. */
@Composable
fun HeaderRing(p: Pocket, left: Float, size: Dp = 104.dp) {
    val hue = hueOf(p)
    val f = glide(left.coerceIn(0f, 1f), 1000)
    Box(Modifier.size(size), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 7.dp.toPx()
            val inset = w / 2
            val ring = Size(this.size.width - w, this.size.height - w)
            drawArc(Color.White.copy(alpha = 0.3f), 0f, 360f, false, Offset(inset, inset), ring, style = Stroke(w))
            if (f > 0.002f) drawArc(Color.White, -90f, 360f * f, false, Offset(inset, inset), ring, style = Stroke(w, cap = StrokeCap.Round))
            drawCircle(lerp(hue.soft, Color.White, 0.3f), this.size.minDimension / 2 - w - 3.dp.toPx())
        }
        PocketArt(p.icon, hue, size * 0.52f)
    }
}
// ---------- Drawing ----------

@Composable
fun Bar(fraction: Float, color: Color, track: Color = C.track, height: Dp = 8.dp, modifier: Modifier = Modifier) {
    val f = glide(fraction.coerceIn(0f, 1f))
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        if (f > 0f) drawRoundRect(color, size = Size((size.width * f).coerceAtLeast(size.height), size.height), cornerRadius = r)
    }
}

