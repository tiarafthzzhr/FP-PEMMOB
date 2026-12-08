package com.snapmap.app.ui.screens.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.snapmap.app.R
import com.snapmap.app.ui.components.AnimatedHeroIcon
import com.snapmap.app.ui.components.pressScale
import com.snapmap.app.ui.theme.SnapMapTheme
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private data class OnboardingPage(val icon: ImageVector, val title: Int, val body: Int)

private val pages = listOf(
    OnboardingPage(Icons.Filled.PhotoCamera, R.string.onb_title_1, R.string.onb_body_1),
    OnboardingPage(Icons.Filled.Map, R.string.onb_title_2, R.string.onb_body_2),
    OnboardingPage(Icons.Filled.AutoAwesome, R.string.onb_title_3, R.string.onb_body_3),
)

/**
 * Onboarding 3 halaman (HorizontalPager). Halaman terakhir meminta izin satu per satu,
 * masing-masing didahului dialog penjelasan. Menolak izin tidak menghalangi masuk aplikasi.
 */
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState { pages.size }
    val isLastPage = pagerState.currentPage == pages.lastIndex
    val extra = SnapMapTheme.extraColors

    // ---- Alur permission bertahap ----
    val steps = remember { permissionSteps() }
    var stepIndex by rememberSaveable { mutableIntStateOf(-1) } // -1 = belum mulai
    var showRationale by rememberSaveable { mutableStateOf(false) }

    fun finish() = viewModel.finish(onFinished)

    /** Cari langkah berikutnya yang izinnya belum diberikan; jika habis → selesai. */
    fun advanceFrom(index: Int) {
        val next = (index + 1 until steps.size).firstOrNull { !steps[it].isGranted(context) }
        if (next == null) {
            showRationale = false
            finish()
        } else {
            stepIndex = next
            showRationale = true
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        advanceFrom(stepIndex) // lanjut walau ditolak; fitur terkait akan menampilkan "izin dibutuhkan"
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(extra.heroGradient))
    ) {
        DecorativeBubbles()

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Tombol lewati
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.End) {
                if (!isLastPage) {
                    TextButton(onClick = { scope.launch { pagerState.animateScrollToPage(pages.lastIndex) } }) {
                        Text(stringResource(R.string.onb_skip), color = Color.White)
                    }
                } else {
                    Spacer(Modifier.height(48.dp))
                }
            }

            HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { page ->
                // Efek parallax: konten mengecil & memudar saat digeser
                val offset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                PageContent(
                    page = pages[page],
                    modifier = Modifier.graphicsLayer {
                        val scale = 1f - (offset * 0.15f).coerceIn(0f, 0.15f)
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - (offset * 0.6f).coerceIn(0f, 0.6f)
                    },
                )
            }

            PageIndicator(count = pages.size, current = pagerState.currentPage)
            Spacer(Modifier.height(24.dp))

            val interaction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    if (isLastPage) advanceFrom(-1)
                    else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                },
                interactionSource = interaction,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .height(56.dp)
                    .pressScale(interaction),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = Color.White,
                ),
            ) {
                AnimatedContent(
                    targetState = isLastPage,
                    transitionSpec = {
                        (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
                    },
                    label = "cta",
                ) { last ->
                    Text(
                        stringResource(if (last) R.string.onb_allow else R.string.onb_next),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    // Dialog penjelasan sebelum tiap permintaan izin
    val step = steps.getOrNull(stepIndex)
    if (showRationale && step != null) {
        AlertDialog(
            onDismissRequest = {},
            icon = { Icon(step.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(step.title), textAlign = TextAlign.Center) },
            text = { Text(stringResource(step.rationale)) },
            confirmButton = {
                Button(onClick = {
                    showRationale = false
                    launcher.launch(step.permissions)
                }) { Text(stringResource(R.string.perm_allow)) }
            },
            dismissButton = {
                TextButton(onClick = { advanceFrom(stepIndex) }) { Text(stringResource(R.string.perm_later)) }
            },
        )
    }
}

@Composable
private fun PageContent(page: OnboardingPage, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AnimatedHeroIcon(icon = page.icon, size = 200.dp)
        Spacer(Modifier.height(32.dp))
        Text(
            stringResource(page.title),
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(page.body),
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
        )
    }
}

/** Titik indikator halaman; titik aktif melebar dengan animasi. */
@Composable
private fun PageIndicator(count: Int, current: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        repeat(count) { index ->
            val selected = index == current
            val width by animateDpAsState(if (selected) 28.dp else 8.dp, label = "dotWidth")
            val color by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.secondary else Color.White.copy(alpha = 0.4f),
                label = "dotColor",
            )
            Box(
                Modifier
                    .padding(horizontal = 4.dp)
                    .size(width = width, height = 8.dp)
                    .background(color, RoundedCornerShape(50))
            )
        }
    }
}

@Composable
private fun DecorativeBubbles() {
    val accent = MaterialTheme.colorScheme.secondary
    Canvas(Modifier.fillMaxSize()) {
        drawCircle(Color.White.copy(alpha = 0.07f), radius = size.width * 0.7f, center = Offset(size.width * 1.1f, size.height * 0.05f))
        drawCircle(Color.White.copy(alpha = 0.05f), radius = size.width * 0.5f, center = Offset(-size.width * 0.1f, size.height * 0.95f))
        drawCircle(accent.copy(alpha = 0.3f), radius = 14.dp.toPx(), center = Offset(size.width * 0.15f, size.height * 0.2f))
        drawCircle(Color.White.copy(alpha = 0.4f), radius = 5.dp.toPx(), center = Offset(size.width * 0.85f, size.height * 0.62f))
    }
}
