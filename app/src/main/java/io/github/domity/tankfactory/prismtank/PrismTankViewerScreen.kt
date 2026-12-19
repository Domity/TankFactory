package io.github.domity.tankfactory.prismtank

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.domity.cybertheme.atoms.CyberSurface
import io.github.domity.cybertheme.atoms.CyberText
import io.github.domity.cybertheme.foundation.CyberTheme
import io.github.domity.cybertheme.molecules.CyberButton
import io.github.domity.cybertheme.molecules.CyberLoading
import io.github.domity.cybertheme.molecules.CyberRangeSlider
import io.github.domity.cybertheme.molecules.CyberSlider
import io.github.domity.cybertheme.molecules.CyberSwitch
import io.github.domity.cybertheme.molecules.RangeHighlight
import io.github.domity.cybertheme.templates.CyberScaffold
import io.github.domity.tankfactory.R
import io.github.domity.tankfactory.ui.components.ImageFormat
import io.github.domity.tankfactory.ui.components.ViewTransform
import io.github.domity.tankfactory.ui.components.applyViewGesture
import io.github.domity.tankfactory.ui.components.fitViewTransform
import io.github.domity.tankfactory.ui.components.maxViewScale
import kotlin.math.roundToInt

@Composable
fun PrismTankViewerScreen(
    viewModel: PrismTankViewerViewModel = viewModel()
) {
    LaunchedEffect(Unit) { viewModel.onScreenEntered() }

    val sourceSize by viewModel.sourceSize.collectAsState()
    val preset by viewModel.preset.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val notice by viewModel.notice.collectAsState()

    var lowerThreshold by remember { mutableIntStateOf(PrismTankViewerViewModel.DEFAULT_LOWER) }
    var upperThreshold by remember { mutableIntStateOf(PrismTankViewerViewModel.DEFAULT_UPPER) }
    var contrast by remember { mutableIntStateOf(0) }
    var fillMode by remember { mutableStateOf(PrismTankCoder.FillMode.NEIGHBOR_AVERAGE) }
    var iterations by remember { mutableIntStateOf(PrismTankViewerViewModel.DEFAULT_ITERATIONS) }
    var saveFormat by remember { mutableStateOf(ImageFormat.WEBP) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = { uri -> viewModel.setImageUri(uri) }
    )

    LaunchedEffect(preset) {
        val loaded = preset ?: return@LaunchedEffect
        lowerThreshold = loaded.lowerThreshold
        upperThreshold = loaded.upperThreshold
        fillMode = PrismTankCoder.FillMode.entries[loaded.fillMode]
        iterations = loaded.iterations
    }

    CyberScaffold(useSafeArea = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CyberSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
                    .clickable { picker.launch("image/*") },
                color = CyberTheme.colors.surface,
                borderWidth = 1.dp,
                borderColor = if (sourceSize != null) CyberTheme.colors.primary else CyberTheme.colors.border
            ) {
                PrismViewport(
                    modifier = Modifier.fillMaxSize().padding(4.dp),
                    viewModel = viewModel,
                    sourceSize = sourceSize,
                    lowerThreshold = lowerThreshold,
                    upperThreshold = upperThreshold,
                    contrast = contrast,
                    fillMode = fillMode,
                    iterations = iterations,
                )
            }

            Spacer(Modifier.height(24.dp))

            CyberSurface(
                modifier = Modifier.fillMaxWidth(),
                color = CyberTheme.colors.surface,
                borderWidth = 1.dp,
                borderColor = CyberTheme.colors.border
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    CyberText(
                        text = stringResource(R.string.prism_tank_threshold, lowerThreshold, upperThreshold),
                        color = CyberTheme.colors.text,
                        style = CyberTheme.typography.body
                    )
                    Spacer(Modifier.height(8.dp))
                    CyberRangeSlider(
                        start = lowerThreshold.toFloat(),
                        end = upperThreshold.toFloat(),
                        onValueChange = { lower, upper ->
                            lowerThreshold = lower.roundToInt()
                            upperThreshold = upper.roundToInt()
                        },
                        range = 0f..255f,
                        minGap = 1f,
                        highlight = RangeHighlight.INSIDE
                    )
                    Spacer(Modifier.height(16.dp))
                    CyberText(
                        text = stringResource(R.string.prism_tank_contrast, contrast),
                        color = CyberTheme.colors.text,
                        style = CyberTheme.typography.body
                    )
                    Spacer(Modifier.height(8.dp))
                    CyberSlider(
                        value = contrast.toFloat(),
                        onValueChange = { contrast = it.roundToInt() },
                        range = PrismPreset.MIN_CONTRAST.toFloat()..PrismPreset.MAX_CONTRAST.toFloat()
                    )
                    Spacer(Modifier.height(16.dp))
                    CyberText(
                        text = stringResource(
                            R.string.prism_tank_fill_mode,
                            stringResource(fillMode.labelRes()),
                        ),
                        color = CyberTheme.colors.text,
                        style = CyberTheme.typography.body
                    )
                    Spacer(Modifier.height(8.dp))
                    CyberSlider(
                        value = fillMode.index.toFloat(),
                        onValueChange = {
                            fillMode = PrismTankCoder.FillMode.entries[it.roundToInt().coerceIn(0, 3)]
                        },
                        range = 0f..3f,
                        steps = 2
                    )
                    Spacer(Modifier.height(16.dp))
                    CyberText(
                        text = stringResource(R.string.prism_tank_iterations, iterations),
                        color = CyberTheme.colors.text,
                        style = CyberTheme.typography.body
                    )
                    Spacer(Modifier.height(8.dp))
                    CyberSlider(
                        value = iterations.toFloat(),
                        onValueChange = {
                            iterations = it.roundToInt().coerceIn(0, PrismPreset.MAX_ITERATIONS)
                        },
                        range = 0f..PrismPreset.MAX_ITERATIONS.toFloat()
                    )
                }
            }

            notice?.let { message ->
                Spacer(Modifier.height(12.dp))
                CyberText(
                    text = message,
                    color = CyberTheme.colors.secondary,
                    style = CyberTheme.typography.body
                )
            }

            Spacer(Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CyberText(
                        text = if (saveFormat == ImageFormat.PNG) {
                            stringResource(R.string.format_png)
                        } else {
                            stringResource(R.string.format_webp)
                        },
                        color = CyberTheme.colors.text,
                        style = CyberTheme.typography.body
                    )
                    Spacer(Modifier.height(4.dp))
                    CyberSwitch(
                        checked = saveFormat == ImageFormat.PNG,
                        onCheckedChange = { saveFormat = if (it) ImageFormat.PNG else ImageFormat.WEBP }
                    )
                }
                CyberButton(
                    text = if (isSaving) stringResource(R.string.saving) else stringResource(R.string.save),
                    onClick = { viewModel.saveDecoded(saveFormat) },
                    enabled = sourceSize != null && !isSaving,
                    modifier = Modifier.width(120.dp),
                    isPrimary = false
                )
            }

            Spacer(Modifier.height(16.dp))

            CyberText(
                text = stringResource(R.string.prism_tank_viewer_tips),
                color = CyberTheme.colors.text,
                style = CyberTheme.typography.body
            )
        }
    }
}

@Composable
private fun PrismViewport(
    modifier: Modifier,
    viewModel: PrismTankViewerViewModel,
    sourceSize: PrismTankViewerViewModel.ImageSize?,
    lowerThreshold: Int,
    upperThreshold: Int,
    contrast: Int,
    fillMode: PrismTankCoder.FillMode,
    iterations: Int,
) {
    val frame by viewModel.viewportFrame.collectAsState()
    val isDecoding by viewModel.isDecoding.collectAsState()
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val frameUi = remember(frame) { frame?.let { it to it.bitmap.asImageBitmap() } }
    var transform by remember(sourceSize, viewportSize) {
        mutableStateOf(
            sourceSize?.let { size ->
                fitViewTransform(size.width, size.height, viewportSize.width, viewportSize.height)
            } ?: ViewTransform(1.0, 0.0, 0.0)
        )
    }

    LaunchedEffect(
        sourceSize, viewportSize,
        lowerThreshold, upperThreshold, contrast, fillMode, iterations,
    ) {
        sourceSize ?: return@LaunchedEffect
        snapshotFlow { transform }.collect { value ->
            viewModel.renderViewport(
                left = value.left,
                top = value.top,
                scale = value.scale,
                viewWidth = viewportSize.width,
                viewHeight = viewportSize.height,
                lowerThreshold = lowerThreshold,
                upperThreshold = upperThreshold,
                contrast = contrast,
                fillMode = fillMode,
                iterations = iterations,
            )
        }
    }

    Box(
        modifier = modifier.onSizeChanged { viewportSize = it },
        contentAlignment = Alignment.Center,
    ) {
        if (sourceSize != null && viewportSize.width > 0 && viewportSize.height > 0) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .pointerInput(sourceSize, viewportSize) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val fit = fitViewTransform(
                                sourceSize.width, sourceSize.height,
                                viewportSize.width, viewportSize.height,
                            )
                            transform = applyViewGesture(
                                current = transform,
                                panX = pan.x.toDouble(),
                                panY = pan.y.toDouble(),
                                zoom = zoom.toDouble(),
                                centroidX = centroid.x.toDouble(),
                                centroidY = centroid.y.toDouble(),
                                contentWidth = sourceSize.width,
                                contentHeight = sourceSize.height,
                                viewWidth = viewportSize.width,
                                viewHeight = viewportSize.height,
                                minScale = fit.scale,
                                maxScale = maxViewScale(fit.scale),
                            )
                        }
                    }
            ) {
                val shown = frameUi ?: return@Canvas
                val currentFrame = shown.first
                val image = shown.second
                val ratio = transform.scale / currentFrame.scale
                val dstLeft = ((currentFrame.left - transform.left) * transform.scale).roundToInt()
                val dstTop = ((currentFrame.top - transform.top) * transform.scale).roundToInt()
                val dstWidth = (image.width * ratio).roundToInt().coerceAtLeast(1)
                val dstHeight = (image.height * ratio).roundToInt().coerceAtLeast(1)
                drawImage(
                    image = image,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(image.width, image.height),
                    dstOffset = IntOffset(dstLeft, dstTop),
                    dstSize = IntSize(dstWidth, dstHeight),
                    filterQuality = FilterQuality.None,
                )
            }
        }
        if (sourceSize == null) {
            CyberText(
                text = stringResource(R.string.select_image).uppercase(),
                color = CyberTheme.colors.textDim,
                style = CyberTheme.typography.body
            )
        }
        if (isDecoding && frame == null) {
            CyberLoading(size = 48.dp, color = CyberTheme.colors.primary)
        }
    }
}

private fun PrismTankCoder.FillMode.labelRes(): Int = when (this) {
    PrismTankCoder.FillMode.NEIGHBOR_AVERAGE -> R.string.prism_tank_fill_neighbor
    PrismTankCoder.FillMode.BLACK -> R.string.prism_tank_fill_black
    PrismTankCoder.FillMode.WHITE -> R.string.prism_tank_fill_white
    PrismTankCoder.FillMode.TRANSPARENT -> R.string.prism_tank_fill_transparent
}
