package app.styleme.closet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import app.styleme.closet.data.Store
import app.styleme.closet.data.Stylist
import kotlin.math.abs

private val FAN = listOf("Casual", "Work", "Night Out", "Weekend", "Vacation", "School", "Gym", "Church")

/** The stylist: describe the occasion, or pick one from the card fan. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StylistScreen() {
    var prompt by rememberSaveable { mutableStateOf("") }
    fun ask() { if (prompt.isNotBlank()) Nav.go(Screen.YourLook(prompt = prompt.trim())) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(bottom = 120.dp)) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Spacer(Modifier.height(28.dp))
            Text("Dress", style = Type.display.copy(fontSize = 56.sp, lineHeight = 54.sp))
            Text("for any", style = Type.display.copy(fontSize = 56.sp, lineHeight = 54.sp))
            Text("moment", style = Type.logo.copy(fontSize = 84.sp, lineHeight = 70.sp), modifier = Modifier.offset(y = (-4).dp))
            Spacer(Modifier.height(10.dp))
            Text(
                "Describe the occasion. StyleMe styles a head-to-toe look from your own closet and shows it on you.",
                style = Type.body.copy(color = Ink.Muted, fontSize = 16.sp, lineHeight = 23.sp),
            )
            Spacer(Modifier.height(20.dp))
            // Prompt bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .shadow(12.dp, CircleShape, ambientColor = Color(0x1A000000), spotColor = Color(0x1A000000))
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(1.dp, Ink.Line, CircleShape)
                    .padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (prompt.isEmpty()) Text("Style me for a job interview…", style = Type.body.copy(color = Ink.Faint))
                    BasicTextField(
                        prompt, { prompt = it }, textStyle = Type.body, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { ask() }),
                    )
                }
                RoundIconButton(Ic.ArrowUp, { ask() }, size = 44.dp, dark = true)
            }
            Spacer(Modifier.height(14.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Black tie, but edgy", "Brunch with friends", "First day of school", "Beach day").forEach { p ->
                    Chip(p) { Nav.go(Screen.YourLook(prompt = p)) }
                }
            }
        }
        Spacer(Modifier.height(30.dp))
        Eyebrow("Explore styles from your closet", Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(16.dp))
        OccasionFan()
    }
}

/** Fanned phone-style cards, one per occasion, each showing the stylist's pick on you. */
@Composable
private fun OccasionFan() {
    val pager = rememberPagerState(initialPage = 2) { FAN.size }
    HorizontalPager(
        pager,
        Modifier.fillMaxWidth().height(380.dp),
        contentPadding = PaddingValues(horizontal = 110.dp),
        pageSpacing = (-14).dp,
        flingBehavior = PagerDefaults.flingBehavior(pager, pagerSnapDistance = PagerSnapDistance.atMost(3)),
    ) { page ->
        val off = (pager.currentPage - page) + pager.currentPageOffsetFraction
        val a = abs(off).coerceAtMost(2f)
        val occ = FAN[page]
        val pick = Stylist.outfits(occ).firstOrNull()
        Box(
            Modifier
                .graphicsLayer {
                    rotationZ = -off.coerceIn(-2f, 2f) * 7f
                    translationY = a * 34.dp.toPx()
                    val s = lerp(1f, 0.82f, a.coerceAtMost(1f))
                    scaleX = s; scaleY = s
                }
                .fillMaxSize()
                .shadow(20.dp, RoundedCornerShape(30.dp), ambientColor = Color(0x33000000), spotColor = Color(0x33000000))
                .clip(RoundedCornerShape(30.dp))
                .background(Ink.Tile)
                .border(3.dp, Color.White, RoundedCornerShape(30.dp))
                .clickable { Nav.go(Screen.YourLook(occasion = occ)) },
        ) {
            if (pick != null) OutfitImage(pick.first, pick.second, Modifier.fillMaxSize(), width = 420)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0x66000000))))
            // the notch, like a phone
            Box(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(width = 54.dp, height = 16.dp).clip(CircleShape).background(Color.White))
            Text(
                occ, style = Type.small.copy(color = Color.White, fontSize = 13.sp),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp).clip(CircleShape).background(Color(0xCC1C1C1E)).padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
    if (Store.tops().isEmpty() || Store.bottoms().isEmpty()) {
        Text(
            "Add a top and a bottom and the stylist will start dressing you.",
            style = Type.small, modifier = Modifier.fillMaxWidth().padding(24.dp),
        )
    }
    Spacer(Modifier.width(0.dp))
}
