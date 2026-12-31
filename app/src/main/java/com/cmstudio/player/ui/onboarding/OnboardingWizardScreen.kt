package com.cmstudio.player.ui.onboarding

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

/**
 * Guided step-by-step fresh-install onboarding & permission wizard with a visual
 * readiness chart and Next / Allow / Skip flow across Android 7–16.
 */
@Composable
fun OnboardingWizardScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val steps = remember { OnboardingPermissionsManager.buildSteps(Build.VERSION.SDK_INT) }
    val permissionSteps = remember(steps) { steps.filter { it.permissions.isNotEmpty() } }

    var currentIndex by remember { mutableIntStateOf(0) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var pendingAutoAdvanceFrom by remember { mutableIntStateOf(-1) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val currentStep = steps[currentIndex]
    val stepGrantedMap = remember(refreshTick, steps) {
        permissionSteps.associate { it.id to OnboardingPermissionsManager.isStepGranted(context, it) }
    }
    val stepLimitedMap = remember(refreshTick, steps) {
        permissionSteps.associate { it.id to OnboardingPermissionsManager.isStepLimited(context, it) }
    }
    val grantedCount = stepGrantedMap.values.count { it }
    val totalPermCount = permissionSteps.size.coerceAtLeast(1)

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
        pendingAutoAdvanceFrom = currentIndex
    }

    LaunchedEffect(pendingAutoAdvanceFrom, refreshTick) {
        if (pendingAutoAdvanceFrom == currentIndex && currentIndex < steps.lastIndex) {
            delay(320L)
            if (pendingAutoAdvanceFrom == currentIndex) {
                pendingAutoAdvanceFrom = -1
                currentIndex++
            }
        }
    }

    BackHandler(enabled = currentIndex > 0) {
        pendingAutoAdvanceFrom = -1
        currentIndex--
    }

    val progressFraction by animateFloatAsState(
        targetValue = (currentIndex + 1).toFloat() / steps.size.toFloat(),
        animationSpec = tween(260),
        label = "onboarding_progress"
    )
    val readinessFraction by animateFloatAsState(
        targetValue = grantedCount.toFloat() / totalPermCount.toFloat(),
        animationSpec = tween(420),
        label = "onboarding_readiness"
    )

    val bgBrush = Brush.verticalGradient(
        listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.surfaceContainerLowest,
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.16f)
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 14.dp)
        ) {
            // Top step navigation & progress bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (currentIndex > 0) {
                    IconButton(
                        onClick = {
                            pendingAutoAdvanceFrom = -1
                            currentIndex--
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(38.dp))
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Step ${currentIndex + 1} of ${steps.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }

                if (currentStep.id != OnboardingStepId.READY) {
                    TextButton(
                        onClick = {
                            pendingAutoAdvanceFrom = -1
                            currentIndex = steps.lastIndex
                        }
                    ) {
                        Text("Skip")
                    }
                } else {
                    Spacer(modifier = Modifier.width(56.dp))
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Compact visual setup chart header strip
            StepFlowChartStrip(
                steps = steps,
                currentIndex = currentIndex,
                grantedMap = stepGrantedMap
            )

            Spacer(modifier = Modifier.height(18.dp))

            AnimatedContent(
                targetState = currentIndex,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally { if (forward) it / 4 else -it / 4 } + fadeIn(tween(220)))
                        .togetherWith(slideOutHorizontally { if (forward) -it / 4 else it / 4 } + fadeOut(tween(160)))
                },
                modifier = Modifier.weight(1f),
                label = "onboarding_step_content"
            ) { idx ->
                val step = steps[idx]
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    when (step.id) {
                        OnboardingStepId.WELCOME -> WelcomeStepBody(
                            permissionSteps = permissionSteps,
                            grantedMap = stepGrantedMap,
                            readinessFraction = readinessFraction
                        )
                        OnboardingStepId.READY -> ReadyStepBody(
                            permissionSteps = permissionSteps,
                            grantedMap = stepGrantedMap,
                            limitedMap = stepLimitedMap,
                            readinessFraction = readinessFraction,
                            grantedCount = grantedCount,
                            totalCount = totalPermCount
                        )
                        else -> PermissionStepBody(
                            step = step,
                            granted = stepGrantedMap[step.id] == true,
                            limited = stepLimitedMap[step.id] == true
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Bottom action buttons
            val isGranted = stepGrantedMap[currentStep.id] == true
            when (currentStep.id) {
                OnboardingStepId.WELCOME -> {
                    Button(
                        onClick = { currentIndex++ },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Text("Get Started", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                    }
                }
                OnboardingStepId.READY -> {
                    Button(
                        onClick = onFinished,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Open MPVX", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    }
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isGranted) {
                            Button(
                                onClick = {
                                    pendingAutoAdvanceFrom = -1
                                    currentIndex++
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Next", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            }
                        } else {
                            Button(
                                onClick = {
                                    permissionLauncher.launch(currentStep.permissions.toTypedArray())
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                            ) {
                                Text("Allow & Continue", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                            }
                            OutlinedButton(
                                onClick = {
                                    pendingAutoAdvanceFrom = -1
                                    currentIndex++
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text(if (currentStep.isOptional) "Not Now" else "Continue Without Access")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepFlowChartStrip(
    steps: List<OnboardingStepSpec>,
    currentIndex: Int,
    grantedMap: Map<OnboardingStepId, Boolean>
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEachIndexed { idx, step ->
            val active = idx == currentIndex
            val done = when (step.id) {
                OnboardingStepId.WELCOME -> idx < currentIndex
                OnboardingStepId.READY -> idx == currentIndex
                else -> grantedMap[step.id] == true
            }
            val dotColor = when {
                done -> Color(0xFF10B981)
                active -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outlineVariant
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (active) 24.dp else 18.dp)
                        .clip(CircleShape)
                        .background(dotColor.copy(alpha = if (active || done) 1f else 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (done) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        Text(
                            text = "${idx + 1}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = step.shortLabel,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WelcomeStepBody(
    permissionSteps: List<OnboardingStepSpec>,
    grantedMap: Map<OnboardingStepId, Boolean>,
    readinessFraction: Float
) {
    ReadinessRingChart(
        fraction = readinessFraction,
        centerTop = "MPVX",
        centerBottom = "Setup"
    )
    Spacer(Modifier.height(22.dp))
    Text(
        text = "Quick Permission Setup",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = "Allow only what you need in a few guided steps so your videos and music load immediately.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(22.dp))
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            permissionSteps.forEach { pStep ->
                PermissionStatusRow(
                    step = pStep,
                    granted = grantedMap[pStep.id] == true,
                    limited = false
                )
            }
        }
    }
}

@Composable
private fun PermissionStepBody(
    step: OnboardingStepSpec,
    granted: Boolean,
    limited: Boolean
) {
    val icon = iconForStep(step.id)
    val badgeColor = when {
        granted && !limited -> Color(0xFF10B981)
        limited -> Color(0xFFF59E0B)
        else -> MaterialTheme.colorScheme.primary
    }
    Box(
        modifier = Modifier
            .size(96.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(badgeColor.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = badgeColor,
            modifier = Modifier.size(46.dp)
        )
    }
    Spacer(Modifier.height(24.dp))
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = badgeColor.copy(alpha = 0.15f)
    ) {
        Text(
            text = when {
                limited -> "Selected Media Allowed"
                granted -> "Already Allowed"
                step.isOptional -> "Optional"
                else -> "Recommended"
            },
            color = badgeColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
        )
    }
    Spacer(Modifier.height(14.dp))
    Text(
        text = step.title,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(10.dp))
    Text(
        text = step.description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 8.dp)
    )
}

@Composable
private fun ReadyStepBody(
    permissionSteps: List<OnboardingStepSpec>,
    grantedMap: Map<OnboardingStepId, Boolean>,
    limitedMap: Map<OnboardingStepId, Boolean>,
    readinessFraction: Float,
    grantedCount: Int,
    totalCount: Int
) {
    ReadinessRingChart(
        fraction = readinessFraction,
        centerTop = "$grantedCount/$totalCount",
        centerBottom = "Allowed"
    )
    Spacer(Modifier.height(22.dp))
    Text(
        text = "You're All Set",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = "Here is your permission chart. Tap Open MPVX to start watching right away.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(20.dp))
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            permissionSteps.forEach { pStep ->
                PermissionStatusRow(
                    step = pStep,
                    granted = grantedMap[pStep.id] == true,
                    limited = limitedMap[pStep.id] == true
                )
            }
        }
    }
}

@Composable
private fun ReadinessRingChart(
    fraction: Float,
    centerTop: String,
    centerBottom: String
) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val activeColor = if (fraction >= 1f) Color(0xFF10B981) else MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier.size(124.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 11.dp.toPx()
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            val sweep = (fraction.coerceIn(0f, 1f) * 360f).coerceAtLeast(18f)
            drawArc(
                color = activeColor,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerTop,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = centerBottom,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PermissionStatusRow(
    step: OnboardingStepSpec,
    granted: Boolean,
    limited: Boolean
) {
    val statusColor = when {
        granted && !limited -> Color(0xFF10B981)
        limited -> Color(0xFFF59E0B)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(statusColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = iconForStep(step.id),
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = step.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = when {
                    limited -> "Limited selection granted"
                    granted -> "Allowed"
                    step.isOptional -> "Optional — allow later"
                    else -> "Recommended"
                },
                style = MaterialTheme.typography.labelSmall,
                color = statusColor
            )
        }
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
            contentDescription = null,
            tint = statusColor,
            modifier = Modifier.size(20.dp)
        )
    }
}

private fun iconForStep(id: OnboardingStepId): ImageVector = when (id) {
    OnboardingStepId.WELCOME -> Icons.Rounded.PlayArrow
    OnboardingStepId.VIDEO_MEDIA -> Icons.Rounded.VideoLibrary
    OnboardingStepId.AUDIO_MEDIA -> Icons.Rounded.LibraryMusic
    OnboardingStepId.NOTIFICATIONS -> Icons.Rounded.NotificationsActive
    OnboardingStepId.READY -> Icons.Rounded.FolderOpen
}
