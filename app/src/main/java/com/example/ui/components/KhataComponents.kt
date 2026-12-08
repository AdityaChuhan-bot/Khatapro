package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ui.theme.KhataMotion
import com.example.ui.theme.KhataNumericTypography
import com.example.ui.theme.KhataTokens
import com.example.ui.theme.LocalKhataColors
import com.example.ui.theme.pressScale
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import java.io.File
import kotlin.math.roundToLong
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Provides a shared NestedScrollConnection from the shell so top-level scrollable screens
 * can smoothly hide the bottom navigation bar on downward scroll and reveal it on upward scroll.
 */
val LocalBottomBarScrollConnection = staticCompositionLocalOf<NestedScrollConnection> {
    object : NestedScrollConnection {}
}

/**
 * Standardized error snackbar helper with a one-tap Retry action.
 */
suspend fun SnackbarHostState.showErrorWithRetry(
    message: String,
    retryLabel: String = "Retry",
    onRetry: () -> Unit
) {
    val result = showSnackbar(
        message = message,
        actionLabel = retryLabel,
        duration = SnackbarDuration.Long
    )
    if (result == SnackbarResult.ActionPerformed) {
        onRetry()
    }
}

/**
 * Consistent secondary-screen TopAppBar with zero double status-bar insets,
 * title in titleMedium, accessible 48.dp back chevron, optional actions, and hairline divider.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KhataTopAppBar(
    title: String,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    backTestTag: String? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Column(modifier = modifier.fillMaxWidth()) {
        TopAppBar(
            windowInsets = WindowInsets(0, 0, 0, 0),
            title = {
                Column(verticalArrangement = Arrangement.Center) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            navigationIcon = {
                if (onBack != null) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBack()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .then(
                                if (backTestTag != null) Modifier.testTag(backTestTag) else Modifier
                            )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                scrolledContainerColor = MaterialTheme.colorScheme.surface
            )
        )
        HorizontalDivider(
            thickness = KhataTokens.DividerThickness,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

/**
 * Standardized Pull-to-Refresh container using Material 3 PullToRefreshBox
 * with subtle haptic confirmation and Navy Platinum themed indicator.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KhataPullToRefreshBox(
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    isRefreshingExternal: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var internalRefreshing by remember { mutableStateOf(false) }
    val state = rememberPullToRefreshState()
    val refreshing = internalRefreshing || isRefreshingExternal

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            if (!internalRefreshing) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                internalRefreshing = true
                onRefresh()
                scope.launch {
                    delay(420)
                    internalRefreshing = false
                }
            }
        },
        state = state,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = refreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = MaterialTheme.colorScheme.surface,
                color = MaterialTheme.colorScheme.primary
            )
        },
        modifier = modifier,
        content = content
    )
}

/**
 * Standardized fintech surface card with crisp hairline border (DarkCardBorder in dark mode),
 * clean elevation, and tactile pressScale feedback.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = KhataTokens.CardRadius,
    contentPadding: Dp = KhataTokens.CardPadding,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val khataColors = LocalKhataColors.current
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val border = remember(khataColors.glassBorder) {
        BorderStroke(KhataTokens.CardBorderWidth, khataColors.glassBorder)
    }
    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            modifier = modifier.pressScale(interactionSource),
            shape = shape,
            color = khataColors.glassSurface,
            border = border,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = khataColors.glassSurface,
            border = border,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}

/**
 * Reusable shimmer skeleton card that adapts cleanly to both Light and Dark Navy Platinum themes.
 */
@Composable
fun ShimmerCard(
    modifier: Modifier = Modifier,
    showAvatar: Boolean = true
) {
    val khataColors = LocalKhataColors.current
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerOffset"
    )
    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            khataColors.shimmerBase,
            khataColors.shimmerHighlight,
            khataColors.shimmerBase
        ),
        start = Offset(translateAnim, 0f),
        end = Offset(translateAnim + 320f, 180f)
    )

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = KhataTokens.CompactCardPadding
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showAvatar) {
                Box(
                    modifier = Modifier
                        .size(KhataTokens.AvatarMd)
                        .clip(CircleShape)
                        .background(shimmerBrush)
                )
                Spacer(Modifier.width(KhataTokens.SpacingMd))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(KhataTokens.SpacingSm)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(KhataTokens.BadgeRadius))
                        .background(shimmerBrush)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.42f)
                        .height(11.dp)
                        .clip(RoundedCornerShape(KhataTokens.BadgeRadius))
                        .background(shimmerBrush)
                )
            }
            Spacer(Modifier.width(KhataTokens.SpacingMd))
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(KhataTokens.ControlRadius))
                    .background(shimmerBrush)
            )
        }
    }
}

/**
 * Convenience shimmer list placeholder rendered while lists refresh or load asynchronously.
 */
@Composable
fun ShimmerListPlaceholder(
    count: Int = 4,
    modifier: Modifier = Modifier,
    showAvatar: Boolean = true
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(KhataTokens.ItemSpacing)
    ) {
        repeat(count) {
            ShimmerCard(showAvatar = showAvatar)
        }
    }
}

/**
 * Smoothly rolls rupee balances from ₹0 on first appearance / re-entry and whenever amounts change,
 * using a graceful deceleration curve so the motion feels fluid and tangible.
 */
@Composable
fun AnimatedRupeeText(
    paise: Long,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    showSign: Boolean = false,
    maxLines: Int = 1,
    animateOnFirstLoad: Boolean = true,
    durationMillis: Int = KhataMotion.DURATION_AMOUNT_MS
) {
    val startVal = remember { if (animateOnFirstLoad) 0f else paise.toFloat() }
    val animatedPaise = remember { Animatable(startVal) }
    LaunchedEffect(paise) {
        if (animatedPaise.value.roundToLong() != paise) {
            animatedPaise.animateTo(
                targetValue = paise.toFloat(),
                animationSpec = tween(
                    durationMillis = durationMillis,
                    easing = KhataMotion.AmountRollEasing
                )
            )
        }
    }
    Text(
        text = MoneyUtils.formatRupees(animatedPaise.value.roundToLong(), showSign = showSign),
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/**
 * Executive Deep Navy Hero Container with subtle multi-layer gradient mesh background,
 * soft shadow elevation, and crisp platinum rim border.
 */
@Composable
fun HeroGlassCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val khataColors = LocalKhataColors.current
    val shape = remember { RoundedCornerShape(KhataTokens.HeroRadius) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = KhataTokens.HeroElevation,
                shape = shape,
                ambientColor = khataColors.heroShadow,
                spotColor = khataColors.heroShadow
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(khataColors.heroStart, khataColors.heroEnd),
                    start = Offset(0f, 0f),
                    end = Offset(920f, 680f)
                )
            )
            .drawBehind {
                // Subtle gradient mesh highlight — upper right cobalt atmospheric sheen
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(khataColors.heroMeshGlowPrimary, Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.14f),
                        radius = size.maxDimension * 0.62f
                    ),
                    radius = size.maxDimension * 0.62f,
                    center = Offset(size.width * 0.88f, size.height * 0.14f)
                )
                // Subtle emerald fintech mesh glow — lower left accent
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(khataColors.heroMeshGlowAccent, Color.Transparent),
                        center = Offset(size.width * 0.12f, size.height * 0.92f),
                        radius = size.maxDimension * 0.50f
                    ),
                    radius = size.maxDimension * 0.50f,
                    center = Offset(size.width * 0.12f, size.height * 0.92f)
                )
                // Crisp architectural top platinum edge rule
                drawLine(
                    color = khataColors.onHero.copy(alpha = if (khataColors.isDark) 0.10f else 0.16f),
                    start = Offset(0f, 1f),
                    end = Offset(size.width, 1f),
                    strokeWidth = KhataTokens.CardBorderWidth.toPx()
                )
            }
            .border(BorderStroke(KhataTokens.CardBorderWidth, khataColors.heroBorder), shape)
            .padding(KhataTokens.HeroPadding)
    ) {
        Column(content = content)
    }
}

/**
 * Smooth 7-day Bezier cashflow sparkline drawn on Canvas with gradient area fill
 * and a soft glowing terminal point.
 */
@Composable
fun CashflowSparkline(
    points: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    contentDescription: String = "7-day net cashflow trend"
) {
    val safePoints = remember(points) {
        if (points.size >= 2) points else listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f)
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(safePoints) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 720, easing = KhataMotion.EmphasizedDecelerate)
        )
    }

    Canvas(
        modifier = modifier.semantics { this.contentDescription = contentDescription }
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val padY = h * 0.16f
        val usableH = (h - padY * 2f).coerceAtLeast(1f)
        val minVal = safePoints.minOrNull() ?: 0f
        val maxVal = safePoints.maxOrNull() ?: 0f
        val range = (maxVal - minVal).takeIf { it > 0.001f } ?: 1f
        val allFlat = (maxVal - minVal) <= 0.001f

        val stepX = w / (safePoints.size - 1).coerceAtLeast(1)
        val coords = safePoints.mapIndexed { idx, value ->
            val x = idx * stepX
            val normalized = if (allFlat) 0.5f else (value - minVal) / range
            val y = h - padY - (normalized * usableH)
            Offset(x, y)
        }

        // Subtle baseline reference
        drawLine(
            color = lineColor.copy(alpha = 0.18f),
            start = Offset(0f, h - padY * 0.4f),
            end = Offset(w, h - padY * 0.4f),
            strokeWidth = 1.dp.toPx()
        )

        val strokePath = Path()
        val fillPath = Path()
        coords.forEachIndexed { idx, pt ->
            val animX = pt.x * progress.value
            val animY = h * 0.5f + (pt.y - h * 0.5f) * progress.value
            if (idx == 0) {
                strokePath.moveTo(animX, animY)
                fillPath.moveTo(animX, h)
                fillPath.lineTo(animX, animY)
            } else {
                val prev = coords[idx - 1]
                val prevX = prev.x * progress.value
                val prevY = h * 0.5f + (prev.y - h * 0.5f) * progress.value
                val ctrlX = (prevX + animX) / 2f
                strokePath.cubicTo(ctrlX, prevY, ctrlX, animY, animX, animY)
                fillPath.cubicTo(ctrlX, prevY, ctrlX, animY, animX, animY)
            }
        }
        val lastPt = coords.last()
        val lastX = lastPt.x * progress.value
        val lastY = h * 0.5f + (lastPt.y - h * 0.5f) * progress.value
        fillPath.lineTo(lastX, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                startY = 0f,
                endY = h
            )
        )
        drawPath(
            path = strokePath,
            color = lineColor,
            style = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
        // Glowing end dot
        drawCircle(
            color = lineColor.copy(alpha = 0.28f),
            radius = 5.5.dp.toPx(),
            center = Offset(lastX, lastY)
        )
        drawCircle(
            color = lineColor,
            radius = 2.8.dp.toPx(),
            center = Offset(lastX, lastY)
        )
    }
}

/**
 * Sticky date section header with clean background surface and thin hairline divider.
 */
@Composable
fun KhataStickyDateHeader(
    dateLabel: String,
    countLabel: String? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = KhataTokens.SpacingSm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!countLabel.isNullOrBlank()) {
                    Text(
                        text = countLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider(
                thickness = KhataTokens.DividerThickness,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}

/**
 * Semantic balance pill for Party rows: crisp tinted container + tabular amount + direction label.
 */
@Composable
fun KhataBalancePill(
    amountPaise: Long,
    label: String,
    accentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(KhataTokens.ControlRadius)
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = KhataTokens.SpacingMd,
                vertical = KhataTokens.SpacingXs + KhataTokens.SpacingXxs
            ),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = MoneyUtils.formatRupees(amountPaise),
                style = KhataNumericTypography.rowAmount,
                color = accentColor,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor.copy(alpha = 0.85f),
                maxLines = 1
            )
        }
    }
}

/**
 * Unified Search Field with consistent geometry, clean surface background, and one-tap clear button.
 */
@Composable
fun KhataSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(KhataTokens.IconMd)
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else null,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium,
        shape = RoundedCornerShape(KhataTokens.ControlRadius),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            focusedBorderColor = MaterialTheme.colorScheme.primary
        ),
        modifier = modifier.fillMaxWidth()
    )
}

/**
 * Standardized 2-column financial summary strip (Receivable / Payable or Given / Received).
 */
@Composable
fun SummaryMetricStrip(
    leftLabel: String,
    leftPaise: Long,
    leftColor: Color,
    rightLabel: String,
    rightPaise: Long,
    rightColor: Color,
    modifier: Modifier = Modifier,
    animateOnFirstLoad: Boolean = true
) {
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = KhataTokens.CardRadius,
        contentPadding = KhataTokens.CompactCardPadding
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = leftLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(KhataTokens.SpacingXxs))
                AnimatedRupeeText(
                    paise = leftPaise,
                    style = KhataNumericTypography.cardAmount,
                    color = leftColor,
                    animateOnFirstLoad = animateOnFirstLoad
                )
            }
            Box(
                modifier = Modifier
                    .width(KhataTokens.DividerThickness)
                    .height(34.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
            Spacer(Modifier.width(KhataTokens.CompactCardPadding))
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = rightLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(KhataTokens.SpacingXxs))
                AnimatedRupeeText(
                    paise = rightPaise,
                    style = KhataNumericTypography.cardAmount,
                    color = rightColor,
                    animateOnFirstLoad = animateOnFirstLoad
                )
            }
        }
    }
}

/**
 * Standardized financial transaction row with KhataNumericTypography.rowAmount and semantic color coding.
 */
@Composable
fun TransactionRowContent(
    partyName: String,
    subtitle: String,
    noteText: String?,
    referenceText: String?,
    amountPaise: Long,
    isGave: Boolean,
    directionLabel: String,
    modifier: Modifier = Modifier
) {
    val khataColors = LocalKhataColors.current
    val accent = if (isGave) khataColors.payable else khataColors.receivable
    val container = if (isGave) khataColors.payableContainer else khataColors.receivableContainer

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(KhataTokens.AvatarSm)
                .clip(RoundedCornerShape(KhataTokens.IconTileRadius))
                .background(container),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isGave) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                contentDescription = directionLabel,
                tint = accent,
                modifier = Modifier.size(KhataTokens.IconSm)
            )
        }
        Spacer(Modifier.width(KhataTokens.SpacingMd))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = partyName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(KhataTokens.SpacingXxs))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!noteText.isNullOrBlank()) {
                Text(
                    text = noteText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!referenceText.isNullOrBlank()) {
                Text(
                    text = "Ref: $referenceText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(KhataTokens.ItemSpacing))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "${if (isGave) "-" else "+"}${MoneyUtils.formatRupees(amountPaise)}",
                style = KhataNumericTypography.rowAmount,
                color = accent,
                maxLines = 1
            )
            Spacer(Modifier.height(KhataTokens.SpacingXxs))
            Text(
                text = directionLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
fun PartyAvatar(
    name: String,
    imagePath: String? = null,
    size: Dp = KhataTokens.AvatarMd,
    isSupplier: Boolean = false
) {
    val initials = remember(name) {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        when {
            parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "?"
        }
    }
    val bgColor = if (isSupplier) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val fgColor = if (isSupplier) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    val context = LocalContext.current
    val file = remember(imagePath) { imagePath?.let { File(it) }?.takeIf { it.exists() } }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
            .border(
                KhataTokens.CardBorderWidth,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (file != null) {
            val imageRequest = remember(file) {
                ImageRequest.Builder(context)
                    .data(file)
                    .crossfade(160)
                    .build()
            }
            AsyncImage(
                model = imageRequest,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
            )
        } else {
            Text(
                text = initials,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = fgColor
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (actionLabel != null && onAction != null) {
            val interaction = remember { MutableInteractionSource() }
            TextButton(
                onClick = onAction,
                interactionSource = interaction,
                contentPadding = PaddingValues(
                    horizontal = KhataTokens.SpacingSm,
                    vertical = KhataTokens.SpacingXs
                ),
                modifier = Modifier
                    .pressScale(interaction)
                    .minimumInteractiveComponentSize()
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun MetricPillCard(
    label: String,
    amountText: String,
    accentColor: Color,
    containerColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null
) {
    GlassCard(
        modifier = modifier,
        cornerRadius = KhataTokens.CardRadius,
        contentPadding = KhataTokens.CompactCardPadding,
        onClick = onClick
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(KhataTokens.SpacingSm))
                    .background(containerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accentColor,
                    modifier = Modifier.size(KhataTokens.IconSm)
                )
            }
            Spacer(Modifier.width(KhataTokens.SpacingSm))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(KhataTokens.ItemSpacing))
        Text(
            text = amountText,
            style = KhataNumericTypography.cardAmount,
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (subtitle != null) {
            Spacer(Modifier.height(KhataTokens.SpacingXxs))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(KhataTokens.BadgeRadius)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                horizontal = KhataTokens.SpacingSm,
                vertical = KhataTokens.SpacingXs
            )
        )
    }
}

/**
 * Illustrated empty state view with layered emblem, crisp hierarchy, and tactile primary CTA.
 */
@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = KhataTokens.SpacingXxl + KhataTokens.SpacingSm, horizontal = KhataTokens.SpacingXxl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Layered fintech emblem illustration
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(KhataTokens.CardRadius))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .border(
                        KhataTokens.CardBorderWidth,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        RoundedCornerShape(KhataTokens.CardRadius)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(Modifier.height(KhataTokens.SpacingLg))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(KhataTokens.SpacingXs + KhataTokens.SpacingXxs))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(KhataTokens.SpacingLg))
            val ctaInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onAction()
                },
                interactionSource = ctaInteraction,
                shape = RoundedCornerShape(KhataTokens.ControlRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(
                    horizontal = KhataTokens.SpacingXl,
                    vertical = KhataTokens.SpacingMd
                ),
                modifier = Modifier
                    .heightIn(min = KhataTokens.ButtonHeight)
                    .pressScale(ctaInteraction)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerField(
    label: String,
    selectedMillis: Long?,
    onDateSelected: (Long?) -> Unit,
    allowClear: Boolean = false,
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    OutlinedCard(
        onClick = { showPicker = true },
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource),
        shape = RoundedCornerShape(KhataTokens.ControlRadius),
        border = BorderStroke(KhataTokens.CardBorderWidth, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = KhataTokens.ButtonHeight)
                .padding(horizontal = KhataTokens.CompactCardPadding, vertical = KhataTokens.ItemSpacing),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(KhataTokens.SpacingXxs))
                Text(
                    text = selectedMillis?.let { DateUtils.formatShortDate(it) } ?: "Not set",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = if (selectedMillis != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (allowClear && selectedMillis != null) {
                    TextButton(onClick = { onDateSelected(null) }) {
                        Text("Clear", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Icon(
                    imageVector = Icons.Outlined.CalendarToday,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    if (showPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedMillis ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { onDateSelected(it) }
                        showPicker = false
                    }
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
