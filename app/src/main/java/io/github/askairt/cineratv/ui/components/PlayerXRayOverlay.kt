package io.github.askairt.cineratv.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.askairt.cineratv.data.network.CastPortraitResolver
import io.github.askairt.cineratv.data.network.TriviaFact
import io.github.askairt.cineratv.model.CastMember
import io.github.askairt.cineratv.ui.theme.AlabasterText
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceElevated
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.JetBrainsMonoFontFamily
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald
import io.github.askairt.cineratv.ui.theme.TerracottaAccent
import kotlinx.coroutines.delay

enum class PlayerXRayTab(val label: String, val tag: String) {
  CAST("Cast", "player_xray_tab_cast"),
  TRIVIA("Trivia", "player_xray_tab_trivia")
}

/**
 * Prime Video X-Ray style dark-room panel layered over live playback.
 *
 * It is a translucent side sheet (not a modal video replacement): the film
 * keeps playing underneath, Back or the close button dismisses only the sheet,
 * and every control is touch-friendly and D-pad focusable via the editorial
 * double-ring.
 */
@Composable
fun PlayerXRayOverlay(
  visible: Boolean,
  title: String,
  cast: List<CastMember>,
  castLoading: Boolean,
  trivia: List<TriviaFact>,
  triviaLoading: Boolean,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  initialTab: PlayerXRayTab = PlayerXRayTab.CAST
) {
  BackHandler(enabled = visible, onBack = onDismiss)

  var selectedTab by remember(initialTab, visible) { mutableStateOf(initialTab) }
  val initialFocus = remember { FocusRequester() }
  LaunchedEffect(visible, initialTab) {
    if (visible) {
      delay(120L)
      runCatching { initialFocus.requestFocus() }
    }
  }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .testTag("player_xray_host")
  ) {
    val compact = maxWidth < 680.dp
    val panelFraction = if (compact) 0.92f else 0.46f
    val panelMaxWidth = if (compact) 620.dp else 560.dp

    AnimatedVisibility(
      visible = visible,
      enter = fadeIn(tween(200)),
      exit = fadeOut(tween(200))
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(CinemaObsidian.copy(alpha = 0.42f))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onDismiss
          )
      )
    }

    AnimatedVisibility(
      visible = visible,
      enter = slideInHorizontally(
        initialOffsetX = { w -> w },
        animationSpec = tween(220, easing = FastOutSlowInEasing)
      ) + fadeIn(tween(200)),
      exit = slideOutHorizontally(
        targetOffsetX = { w -> w },
        animationSpec = tween(200, easing = FastOutSlowInEasing)
      ) + fadeOut(tween(180)),
      modifier = Modifier.align(Alignment.CenterEnd)
    ) {
      Surface(
        modifier = Modifier
          .fillMaxHeight()
          .fillMaxWidth(panelFraction)
          .widthIn(max = panelMaxWidth)
          .testTag("player_xray_overlay"),
        shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp),
        color = CinemaObsidian.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, AlabasterText.copy(alpha = 0.08f))
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "X-RAY",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                color = ProjectorAmber
              )
              Text(
                text = title.ifBlank { "Now Playing" },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                text = "Cast, production notes and background",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            IconButton(
              onClick = onDismiss,
              modifier = Modifier
                .size(40.dp)
                .testTag("player_xray_close")
            ) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Close X-Ray",
                tint = MaterialTheme.colorScheme.onSurface
              )
            }
          }

          Spacer(Modifier.height(12.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            PlayerXRayTab.entries.forEach { tab ->
              XRayTabButton(
                tab = tab,
                selected = selectedTab == tab,
                onClick = { selectedTab = tab },
                focusRequester = if (tab == initialTab) initialFocus else null,
                modifier = Modifier.weight(1f)
              )
            }
          }

          Spacer(Modifier.height(12.dp))

          when (selectedTab) {
            PlayerXRayTab.CAST -> XRayCastTab(
              cast = cast,
              isLoading = castLoading,
              modifier = Modifier.weight(1f)
            )
            PlayerXRayTab.TRIVIA -> XRayTriviaTab(
              trivia = trivia,
              isLoading = triviaLoading,
              modifier = Modifier.weight(1f)
            )
          }
        }
      }
    }
  }
}

@Composable
private fun XRayTabButton(
  tab: PlayerXRayTab,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  focusRequester: FocusRequester? = null
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  val shape = RoundedCornerShape(10.dp)

  Box(
    modifier = modifier
      .testTag(tab.tag)
      .editorialDoubleRing(focused = isFocused, shape = shape, scaleOnFocus = 1.03f)
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .height(40.dp)
        .clip(shape)
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .focusable(interactionSource = interactionSource)
        .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
      shape = shape,
      color = if (selected) ProjectorAmber.copy(alpha = 0.16f) else CinemaObsidian.copy(alpha = 0.45f),
      border = BorderStroke(
        1.dp,
        if (selected) ProjectorAmber.copy(alpha = 0.75f) else CinemaOutline.copy(alpha = 0.4f)
      )
    ) {
      Box(contentAlignment = Alignment.Center) {
        Text(
          text = tab.label,
          style = MaterialTheme.typography.labelLarge,
          color = if (selected || isFocused) ProjectorAmber else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
          maxLines = 1
        )
      }
    }
  }
}

@Composable
private fun XRayCastTab(
  cast: List<CastMember>,
  isLoading: Boolean,
  modifier: Modifier = Modifier
) {
  when {
    cast.isEmpty() && isLoading -> XRayLoadingState(
      message = "Loading cast…",
      modifier = modifier
    )
    cast.isEmpty() -> XRayEmptyState(
      icon = Icons.Filled.Person,
      title = "No cast details",
      body = "Cast information isn't available for this title.",
      modifier = modifier
    )
    else -> LazyColumn(
      modifier = modifier
        .fillMaxWidth()
        .testTag("player_xray_cast_list"),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(bottom = 12.dp)
    ) {
      itemsIndexed(
        items = cast,
        key = { index, member -> "xray_cast_${index}_${member.name}" }
      ) { _, member ->
        XRayCastRow(member = member)
      }
    }
  }
}

@Composable
private fun XRayCastRow(member: CastMember) {
  var photoUrl by remember(member.name, member.photoUrl) {
    mutableStateOf(member.photoUrl?.takeIf { it.isNotBlank() })
  }
  LaunchedEffect(member.name, member.photoUrl) {
    if (photoUrl.isNullOrBlank()) {
      photoUrl = try {
        CastPortraitResolver.resolvePortraitUrl(member.name)
      } catch (_: Throwable) {
        null
      }
    }
  }
  val initials = remember(member.name) { xrayInitials(member.name) }
  val tint = remember(member.name) {
    val palette = listOf(ProjectorAmber, TerracottaAccent, StreamReadyEmerald, CinemaOutline)
    palette[(member.name.hashCode() and Int.MAX_VALUE) % palette.size]
  }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("xray_cast_${member.name}"),
    shape = RoundedCornerShape(12.dp),
    color = CinemaObsidian.copy(alpha = 0.35f),
    border = BorderStroke(1.dp, AlabasterText.copy(alpha = 0.06f))
  ) {
    Row(
      modifier = Modifier.padding(8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Box(
        modifier = Modifier
          .width(52.dp)
          .height(68.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(CinemaSurfaceHigh)
      ) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(tint.copy(alpha = 0.45f), CinemaSurfaceElevated)
              )
            ),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = initials,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = AlabasterText.copy(alpha = 0.9f)
          )
        }
        if (!photoUrl.isNullOrBlank()) {
          val portraitContext = LocalContext.current
          val portraitRequest = remember(photoUrl) {
            ImageRequest.Builder(portraitContext)
              .data(photoUrl)
              .addHeader("User-Agent", "CineraTV/1.8 (Android; editorial media client)")
              .crossfade(true)
              .build()
          }
          AsyncImage(
            model = portraitRequest,
            contentDescription = member.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp)
      ) {
        Text(
          text = member.name,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        val role = member.character?.takeIf { it.isNotBlank() }
        if (role != null) {
          Text(
            text = role.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        } else {
          Text(
            text = "CAST",
            style = MaterialTheme.typography.labelSmall,
            color = ProjectorAmber,
            maxLines = 1
          )
        }
      }
    }
  }
}

@Composable
private fun XRayTriviaTab(
  trivia: List<TriviaFact>,
  isLoading: Boolean,
  modifier: Modifier = Modifier
) {
  when {
    trivia.isEmpty() && isLoading -> XRayLoadingState(
      message = "Pulling production notes…",
      modifier = modifier
    )
    trivia.isEmpty() -> XRayEmptyState(
      icon = Icons.Filled.Info,
      title = "No trivia yet",
      body = "We couldn't find production notes for this title.",
      modifier = modifier
    )
    else -> LazyColumn(
      modifier = modifier
        .fillMaxWidth()
        .testTag("player_xray_trivia_list"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      contentPadding = PaddingValues(bottom = 12.dp)
    ) {
      itemsIndexed(
        items = trivia,
        key = { index, fact -> "xray_trivia_${index}_${fact.category}" }
      ) { index, fact ->
        XRayTriviaCard(fact = fact, index = index)
      }
    }
  }
}

@Composable
private fun XRayTriviaCard(fact: TriviaFact, index: Int) {
  val accent = triviaAccent(fact.category)
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("xray_trivia_card_$index"),
    shape = RoundedCornerShape(12.dp),
    color = CinemaObsidian.copy(alpha = 0.42f),
    border = BorderStroke(1.dp, AlabasterText.copy(alpha = 0.08f))
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Surface(
        shape = RoundedCornerShape(5.dp),
        color = accent.copy(alpha = 0.16f)
      ) {
        Text(
          text = fact.category.uppercase(),
          fontFamily = JetBrainsMonoFontFamily,
          fontSize = 10.sp,
          letterSpacing = 1.sp,
          color = accent,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
      }
      Text(
        text = fact.text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
      )
    }
  }
}

private fun triviaAccent(category: String): Color {
  val key = category.uppercase()
  return when {
    key.contains("PRODUCTION") || key.contains("RELEASE") || key.contains("CASTING") -> ProjectorAmber
    key.contains("TRIVIA") || key.contains("RECEPTION") || key.contains("MUSIC") -> StreamReadyEmerald
    key.contains("BACKGROUND") || key.contains("LEGACY") -> TerracottaAccent
    else -> AlabasterText
  }
}

@Composable
private fun XRayLoadingState(message: String, modifier: Modifier = Modifier) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      CircularProgressIndicator(
        color = ProjectorAmber,
        strokeWidth = 2.dp,
        modifier = Modifier.size(28.dp)
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

@Composable
private fun XRayEmptyState(
  icon: ImageVector,
  title: String,
  body: String,
  modifier: Modifier = Modifier
) {
  Box(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 12.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.size(30.dp)
      )
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center
      )
      Text(
        text = body,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
      )
    }
  }
}

/**
 * Left-aligned paused-state trivia snippet constrained to the left column
 * (~36% width, clamped to 210..330dp) directly below the player Title and
 * Subtitle. Uses a self-contained focusable Box rather than [TvFocusableSurface]
 * so the inner layout never stretches across the full screen width.
 */
@Composable
fun PlayerTriviaSnippetChip(
  fact: TriviaFact,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  val snippetShape = RoundedCornerShape(8.dp)

  Box(
    modifier = modifier
      .fillMaxWidth(0.36f)
      .widthIn(min = 210.dp, max = 330.dp)
      .editorialDoubleRing(
        focused = isFocused,
        shape = snippetShape,
        unfocusedHairline = false,
        scaleOnFocus = 1.02f
      )
      .clip(snippetShape)
      .background(
        Brush.horizontalGradient(
          colors = listOf(
            CinemaObsidian.copy(alpha = 0.42f),
            Color.Transparent
          )
        )
      )
      .focusable(interactionSource = interactionSource)
      .clickable(
        interactionSource = interactionSource,
        indication = null,
        onClick = onClick
      )
      .testTag("player_trivia_chip")
  ) {
    Row(
      modifier = Modifier
        .height(IntrinsicSize.Min)
        .padding(end = 10.dp, top = 4.dp, bottom = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.Top
    ) {
      Box(
        modifier = Modifier
          .width(2.dp)
          .fillMaxHeight()
          .background(ProjectorAmber, RoundedCornerShape(999.dp))
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        Text(
          text = "XRAY",
          fontFamily = JetBrainsMonoFontFamily,
          fontSize = 10.sp,
          letterSpacing = 1.2.sp,
          color = ProjectorAmber.copy(alpha = 0.92f),
          maxLines = 1
        )
        Text(
          text = fact.text,
          style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
          color = AlabasterText.copy(alpha = 0.88f),
          minLines = 3,
          maxLines = 5,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

private fun xrayInitials(name: String): String {
  val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
  return when {
    parts.isEmpty() -> "?"
    parts.size == 1 -> parts[0].take(2).uppercase()
    else -> "${parts[0].first()}${parts[1].first()}".uppercase()
  }
}
