package dev.wonderdesk.abacus

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.BatteryManager
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalLifecycleOwner
import dev.wonderdesk.shared.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.*

/*
 * The measuring tools: the phone's sensors and camera turned into a level, a ruler, a camera ruler for distance and height, a compass,
 * a thermometer, a sound meter, a light meter, a motion meter, an altimeter and a magnet finder.
 */

val MEASURE_TOOLS = listOf("Level", "Ruler", "Camera ruler", "Compass", "Temperature", "Sound", "Light", "Motion", "Air pressure", "Magnet")

@Composable
fun MeasureTool(i: Int) {
    when (MEASURE_TOOLS.getOrNull(i)) {
        "Level" -> Level()
        "Ruler" -> Ruler()
        "Camera ruler" -> CameraRuler()
        "Compass" -> Compass()
        "Temperature" -> Temperature()
        "Sound" -> SoundMeter()
        "Light" -> LightMeter()
        "Motion" -> Motion()
        "Air pressure" -> AirPressure()
        else -> MagnetFinder()
    }
}

/* ------------------------------------------------ sensors ------------------------------------------------ */

private class Reading(val values: FloatArray, val accuracy: Int)

/** Live readings from one sensor while this screen is showing, or null when the phone does not have it. */
@Composable
private fun rememberSensor(type: Int, rate: Int = SensorManager.SENSOR_DELAY_GAME): State<Reading?> {
    val context = LocalContext.current
    val state = remember(type) { mutableStateOf<Reading?>(null) }
    DisposableEffect(type) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val s = sm.getDefaultSensor(type)
        var acc = SensorManager.SENSOR_STATUS_ACCURACY_HIGH
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { state.value = Reading(e.values.copyOf(), acc) }
            override fun onAccuracyChanged(sensor: Sensor, a: Int) { acc = a; state.value?.let { state.value = Reading(it.values, a) } }
        }
        if (s != null) sm.registerListener(l, s, rate)
        onDispose { sm.unregisterListener(l) }
    }
    return state
}

@Composable
private fun hasSensor(type: Int): Boolean {
    val context = LocalContext.current
    return remember(type) { (context.getSystemService(Context.SENSOR_SERVICE) as SensorManager).getDefaultSensor(type) != null }
}

/** Gravity in the phone's own axes, smoothed so the needles settle instead of shaking. */
@Composable
private fun rememberGravity(): FloatArray? {
    val type = if (hasSensor(Sensor.TYPE_GRAVITY)) Sensor.TYPE_GRAVITY else Sensor.TYPE_ACCELEROMETER
    val raw = rememberSensor(type)
    var smooth by remember { mutableStateOf<FloatArray?>(null) }
    // Eased on the screen's own clock, so it always settles on the latest reading even when the sensor goes quiet.
    LaunchedEffect(Unit) {
        while (isActive) withFrameMillis {
            val r = raw.value?.values ?: return@withFrameMillis
            val s = smooth
            smooth = if (s == null) r.copyOf(3) else FloatArray(3) { i -> s[i] + (r[i] - s[i]) * .2f }
        }
    }
    return smooth
}

/** A reading eased towards its latest value on the screen's clock (angles go the short way round when [angle] is set). */
@Composable
private fun rememberEased(target: Float?, rate: Float, angle: Boolean = false): Float? {
    val latest by rememberUpdatedState(target)
    var v by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(Unit) {
        while (isActive) withFrameMillis {
            val t = latest ?: return@withFrameMillis
            val cur = v
            v = when {
                cur == null -> t
                angle -> (cur + ((((t - cur) + 540f) % 360f) - 180f) * rate + 360f) % 360f
                else -> cur + (t - cur) * rate
            }
        }
    }
    return v
}

@Composable
private fun Missing(what: String) {
    val p = wonderPalette()
    Panel { Text("This phone doesn't have $what.", Modifier.padding(16.dp), color = p.secondaryText) }
}

@Composable
private fun BigValue(value: String, label: String? = null, color: Color? = null) {
    val p = wonderPalette()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold), color = color ?: p.text, textAlign = TextAlign.Center)
        if (label != null) Text(label, style = MaterialTheme.typography.titleSmall, color = p.accent, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Hint(text: String) {
    val p = wonderPalette()
    Text(text, Modifier.fillMaxWidth().padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = p.secondaryText, textAlign = TextAlign.Center)
}

/** A rolling line of the last few seconds of readings. */
@Composable
private fun Trace(values: List<Float>, modifier: Modifier = Modifier, min: Float? = null, max: Float? = null) {
    val p = wonderPalette()
    Canvas(modifier.fillMaxWidth().height(90.dp).clip(RoundedCornerShape(12.dp)).background(p.accent.copy(alpha = .08f))) {
        if (values.size < 2) return@Canvas
        val lo = min ?: values.min(); val hi = (max ?: values.max()).let { if (it - lo < 1e-3f) lo + 1f else it }
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1).toFloat(); val y = size.height * (1f - ((v - lo) / (hi - lo)).coerceIn(0f, 1f)) * .9f + size.height * .05f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, p.accent, style = Stroke(4f, cap = StrokeCap.Round))
    }
}

/** The last [n] readings for a [Trace], sampled ten times a second so the line keeps moving even while the value holds still. */
@Composable
private fun rememberHistory(value: Float?, n: Int = 120): List<Float> {
    val latest by rememberUpdatedState(value)
    var list by remember { mutableStateOf(emptyList<Float>()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            latest?.takeIf { it.isFinite() }?.let { v -> list = (list + v).takeLast(n) }
            delay(100)
        }
    }
    return list
}

private fun prefs(c: Context) = c.getSharedPreferences("measure", Context.MODE_PRIVATE)

/* ------------------------------------------------ level ------------------------------------------------ */

@Composable
private fun Level() {
    val p = wonderPalette()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var mode by rememberSaveable { mutableIntStateOf(0) }
    val g = rememberGravity() ?: return Missing("a motion sensor")
    var zero by remember { mutableStateOf(prefs(context).let { floatArrayOf(it.getFloat("lx", 0f), it.getFloat("ly", 0f), it.getFloat("le", 0f)) }) }
    val norm = sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2]).coerceAtLeast(.1f)
    // Surface: how far each way the phone tips from flat. Edge: the angle of the phone's side against the horizon. Slope: the steepness of what it lies on.
    val tipX = Math.toDegrees(atan2(g[0].toDouble(), g[2].toDouble())).toFloat() - zero[0]
    val tipY = Math.toDegrees(atan2(g[1].toDouble(), g[2].toDouble())).toFloat() - zero[1]
    val edgeRaw = Math.toDegrees(atan2(g[0].toDouble(), g[1].toDouble())).toFloat()
    val edge = (((edgeRaw - zero[2]) + 405f) % 90f) - 45f
    val slope = Math.toDegrees(acos((g[2] / norm).coerceIn(-1f, 1f).toDouble())).toFloat()
    // The scene leans with the phone: beads roll to the low end and the bubbles run uphill, like the bubble in the vial.
    SideEffect { SceneFeed.tilting = true; SceneFeed.tiltX = (-g[0] / norm).coerceIn(-1f, 1f); SceneFeed.tiltY = (g[1] / norm).coerceIn(-1f, 1f) }
    DisposableEffect(Unit) { onDispose { SceneFeed.tilting = false } }
    val off = when (mode) { 0 -> hypot(tipX, tipY); 1 -> abs(edge); else -> slope }
    val level = mode != 2 && off < .3f
    LaunchedEffect(level) { if (level) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    val good = Color(0xFF2EAE4E)
    Segmented(listOf("Surface", "Edge", "Slope"), mode, Modifier.fillMaxWidth()) { mode = it }
    Panel {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (mode) {
                0 -> {
                    Canvas(Modifier.size(240.dp)) {
                        val c = center; val r = size.minDimension / 2
                        drawCircle(Brush.radialGradient(listOf(Color(0xFFE8FFD0), Color(0xFFB6E07A), Color(0xFF7FB03E)), c, r), r, c)
                        drawCircle(Color.Black.copy(.35f), r, c, style = Stroke(5f))
                        for (k in 1..3) drawCircle(Color.Black.copy(.18f), r * k / 4f, c, style = Stroke(2f))
                        drawLine(Color.Black.copy(.2f), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 2f); drawLine(Color.Black.copy(.2f), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 2f)
                        val k = r * .8f / 15f
                        val bx = (tipX * k).coerceIn(-r * .8f, r * .8f); val by = (-tipY * k).coerceIn(-r * .8f, r * .8f)
                        val b = Offset(c.x + bx, c.y + by)
                        drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFF4FFE8), Color(0x66FFFFFF)), Offset(b.x - r * .04f, b.y - r * .04f), r * .17f), r * .15f, b)
                        drawCircle(if (level) good else Color.Black.copy(.3f), r * .15f, b, style = Stroke(3f))
                    }
                    BigValue(if (level) "Level" else "%.1f°".format(off), "Side to side %.1f°  ·  End to end %.1f°".format(abs(tipX), abs(tipY)), if (level) good else null)
                    if (slope > 60f) { Hint("The phone is standing up, so this flat bubble can't read it. Lay it down on the surface, or measure an edge instead."); WButton("Measure an edge instead", { mode = 1 }, kind = ButtonKind.Secondary) }
                    else Hint("Lay the phone on the surface. The bubble floats to the high side.")
                }
                1 -> {
                    Canvas(Modifier.fillMaxWidth().height(90.dp)) {
                        val h = size.height; val w = size.width
                        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF0FFD8), Color(0xFFB6E07A), Color(0xFF8CBC4A))), Offset(0f, h * .2f), Size(w, h * .6f), CornerRadius(h * .3f))
                        drawRoundRect(Color.Black.copy(.35f), Offset(0f, h * .2f), Size(w, h * .6f), CornerRadius(h * .3f), style = Stroke(4f))
                        drawLine(Color.Black.copy(.4f), Offset(w / 2 - h * .45f, h * .2f), Offset(w / 2 - h * .45f, h * .8f), 3f); drawLine(Color.Black.copy(.4f), Offset(w / 2 + h * .45f, h * .2f), Offset(w / 2 + h * .45f, h * .8f), 3f)
                        val bx = w / 2 + (edge / 10f).coerceIn(-1f, 1f) * (w / 2 - h * .5f)
                        drawRoundRect(Brush.verticalGradient(listOf(Color.White, Color(0xCCFFFFFF))), Offset(bx - h * .4f, h * .28f), Size(h * .8f, h * .44f), CornerRadius(h * .22f))
                        drawRoundRect(if (level) good else Color.Black.copy(.3f), Offset(bx - h * .4f, h * .28f), Size(h * .8f, h * .44f), CornerRadius(h * .22f), style = Stroke(3f))
                    }
                    BigValue(if (level) "Level" else "%.1f°".format(abs(edge)), if (level) "Straight" else if (edge > 0) "Lower the right end" else "Lower the left end", if (level) good else null)
                    if (slope < 30f) { Hint("The phone is lying flat, so an edge can't be read. Stand it on its long or short edge against a shelf, picture frame or wall, or measure the surface instead."); WButton("Measure a surface instead", { mode = 0 }, kind = ButtonKind.Secondary) }
                    else Hint("Stand the phone on its long or short edge against a shelf, picture frame or wall.")
                }
                else -> {
                    val grade = tan(Math.toRadians(slope.toDouble())).let { if (it.isFinite()) it * 100 else 0.0 }
                    val pitch = 12.0 * tan(Math.toRadians(slope.toDouble()))
                    Canvas(Modifier.fillMaxWidth().height(130.dp)) {
                        val w = size.width; val h = size.height; val base = Offset(w * .1f, h * .9f)
                        val len = w * .8f; val a = Math.toRadians(slope.coerceIn(0f, 80f).toDouble())
                        val end = Offset(base.x + (len * cos(a)).toFloat(), base.y - (len * sin(a)).toFloat().coerceAtMost(h * .85f))
                        drawLine(p.secondaryText.copy(.4f), base, Offset(base.x + len, base.y), 4f)
                        drawLine(p.accent, base, end, 10f, StrokeCap.Round)
                        drawArc(p.accent.copy(.5f), -slope.coerceIn(0f, 80f), slope.coerceIn(0f, 80f), true, Offset(base.x - 60f, base.y - 60f), Size(120f, 120f))
                    }
                    BigValue("%.1f°".format(slope), "Grade %.0f%%  ·  Roof pitch %.1f in 12".format(grade, pitch))
                    Hint("Lay the phone on a ramp, roof, path or table to see how steep it is.")
                }
            }
        }
    }
    if (mode != 2) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        WButton("Set as zero", {
            zero = when (mode) {
                0 -> floatArrayOf(tipX + zero[0], tipY + zero[1], zero[2])
                1 -> floatArrayOf(zero[0], zero[1], zero[2] + edge)
                else -> zero
            }
            prefs(context).edit().putFloat("lx", zero[0]).putFloat("ly", zero[1]).putFloat("le", zero[2]).apply()
        }, Modifier.weight(1f))
        WButton("Reset", { zero = floatArrayOf(0f, 0f, 0f); prefs(context).edit().remove("lx").remove("ly").remove("le").apply() }, Modifier.weight(1f), kind = ButtonKind.Plain)
    }
    if (mode != 2) Hint("Set as zero if your phone case or camera bump makes it sit at a slight angle.")
}

/* ------------------------------------------------ ruler ------------------------------------------------ */

@Composable
private fun Ruler() {
    val p = wonderPalette()
    val context = LocalContext.current
    // Re-read when coming back from the ruler, so the last measurement shows here.
    val resumed = rememberIsResumed()
    val last = remember(resumed) { RulerPrefs.last(context) }
    val inches = remember(resumed) { RulerPrefs.inches(context) }
    val scale = remember(resumed) { RulerPrefs.scale(context) }
    Panel {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Canvas(Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFFFF3C4))) {
                val ink = Color(0xFF3A2A10); val step = size.width / 60f
                for (i in 0..60) { val len = when { i % 10 == 0 -> .6f; i % 5 == 0 -> .42f; else -> .25f } * size.height; drawLine(ink, Offset(i * step, 0f), Offset(i * step, len), if (i % 10 == 0) 3f else 1.5f) }
            }
            BigValue(if (last > 0f) lengthText(last, inches) else "Ready", if (last > 0f) "Last measurement" else null)
            WButton("Open the ruler", { context.startActivity(android.content.Intent(context, RulerActivity::class.java)) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary)
            Hint("The ruler fills the screen and starts at its very top edge: rest one end of the object against the top of the phone, then drag the red line to the other end. Centimetres down the left, inches down the right.")
            Text(if (abs(scale - 1f) > .001f) "Scale checked with a card (%+.1f%%)".format((scale - 1f) * 100f) else "For the most exact readings, use Check scale with a bank card once.",
                style = MaterialTheme.typography.bodySmall, color = p.secondaryText, textAlign = TextAlign.Center)
        }
    }
}

/* ------------------------------------------------ camera ruler ------------------------------------------------ */

/** What the back camera sees, while this is on screen. Nothing is recorded. */
@Composable
@androidx.annotation.OptIn(androidx.camera.camera2.interop.ExperimentalCamera2Interop::class)
private fun CameraPreview(modifier: Modifier, onFov: ((Pair<Float, Float>) -> Unit)? = null) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val fovSink = rememberUpdatedState(onFov)
    AndroidView(factory = { ctx ->
        val view = PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }; val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            val builder = Preview.Builder().setTargetAspectRatio(androidx.camera.core.AspectRatio.RATIO_4_3)
            if (fovSink.value != null) {
                // Read what the camera really uses (zoom, crop, which lens) from each frame's own metadata, so the field of view is not a guess.
                val main = android.os.Handler(android.os.Looper.getMainLooper()); var last = 0L
                androidx.camera.camera2.interop.Camera2Interop.Extender(builder).setSessionCaptureCallback(object : android.hardware.camera2.CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureCompleted(session: android.hardware.camera2.CameraCaptureSession, request: android.hardware.camera2.CaptureRequest, result: android.hardware.camera2.TotalCaptureResult) {
                        val now = android.os.SystemClock.elapsedRealtime(); if (now - last < 700) return; last = now
                        runCatching {
                            val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
                            val phys = result.get(android.hardware.camera2.CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID)
                            val ch = cm.getCameraCharacteristics(phys ?: session.device.id)
                            val f = result.get(android.hardware.camera2.CaptureResult.LENS_FOCAL_LENGTH) ?: return
                            fieldOfView(ch, f, result.get(android.hardware.camera2.CaptureResult.SCALER_CROP_REGION))?.let { r -> main.post { fovSink.value?.invoke(r) } }
                        }.onFailure { android.util.Log.w("AbacusFov", "field of view failed", it) }
                    }
                })
            }
            val provider = future.get(); val preview = builder.build().also { it.setSurfaceProvider(view.surfaceProvider) }
            runCatching { provider.unbindAll(); provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview) }
        }, ContextCompat.getMainExecutor(ctx))
        view
    }, modifier, onRelease = { runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() } })
}

/** Half the field of view (as tangents: across the portrait width, up the portrait height) from a camera's specs, the lens' focal length and the crop in use. */
private fun fieldOfView(ch: android.hardware.camera2.CameraCharacteristics, f: Float, crop: android.graphics.Rect?): Pair<Float, Float>? {
    val size = ch.get(android.hardware.camera2.CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return null
    val act = ch.get(android.hardware.camera2.CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return null
    val pix = ch.get(android.hardware.camera2.CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
    if (f <= 0f) return null
    // The physical size covers every pixel, but only the active part takes pictures, and zoom crops it further.
    val kx = if (pix != null && pix.width > 0) act.width().toFloat() / pix.width else 1f
    val ky = if (pix != null && pix.height > 0) act.height().toFloat() / pix.height else 1f
    val c = crop?.takeIf { it.width() > 0 && it.height() > 0 } ?: android.graphics.Rect(0, 0, act.width(), act.height())
    val visW = size.width * kx * min(1f, c.width().toFloat() / act.width())
    val visH = size.height * ky * min(1f, c.height().toFloat() / act.height())
    val lo = min(visW, visH); val hi = min(max(visW, visH), lo * 4f / 3f)   // the preview is a 4:3 picture
    return (lo / 2f / f) to (hi / 2f / f)
}

/** Half the field of view of the back camera as tangents (across the portrait width, up the portrait height), from the camera's own specs. */
private fun cameraHalfTangents(context: Context): Pair<Float, Float> {
    val fallback = tan(Math.toRadians(33.0)).toFloat() to (tan(Math.toRadians(33.0)) * 4.0 / 3.0).toFloat()
    return runCatching {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.LENS_FACING) == android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK } ?: return fallback
        val ch = cm.getCameraCharacteristics(id)
        val f = ch.get(android.hardware.camera2.CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: return fallback
        fieldOfView(ch, f, null) ?: fallback
    }.getOrDefault(fallback)
}

private class FloorPoint(val east: Float, val north: Float)

@Composable
private fun CameraRuler() {
    val p = wonderPalette()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val metric = !java.util.Locale.getDefault().country.let { it == "US" || it == "LR" || it == "MM" }
    var heightText by rememberSaveable { mutableStateOf(prefs(context).getString("eye", null) ?: if (metric) "150" else "59") }
    // A correction learned from measuring something of known length: every distance scales with the phone's height, so it scales that.
    var calib by remember { mutableFloatStateOf(prefs(context).getFloat("camScale", 1f)) }
    var knownText by rememberSaveable { mutableStateOf("") }
    // Out of the box the ruler can be well off (lens, how the phone reports tilt, the height typed), so it measures nothing
    // until it has been checked against something of known length on this phone.
    var calibrated by remember { mutableStateOf(prefs(context).getBoolean("camCalibrated", false)) }
    var calibrating by rememberSaveable { mutableStateOf(false) }
    val needCal = !calibrated || calibrating
    // The calibration is walked through one step at a time: 0 height, 1 lay the length down; then the points decide (2, 3, 4).
    var calStep by rememberSaveable { mutableIntStateOf(0) }
    val eyeM = (heightText.toFloatOrNull() ?: 0f).let { if (metric) it / 100f else it * .0254f } * calib
    // Starts from the camera's specs, then follows what the live preview reports (zoom, crop, which lens).
    var fov by remember { mutableStateOf(cameraHalfTangents(context)) }
    val (tanW, tanH) = fov
    // The sensor angles are in the phone's own upright frame, so the picture must stay upright too: turn the screen only after leaving this tool.
    DisposableEffect(Unit) {
        val act = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull()
        val before = act?.requestedOrientation
        act?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose { if (act != null && before != null) act.requestedOrientation = before }
    }
    // The game rotation vector ignores the magnetometer, so points stay put on the floor instead of swimming near metal and wiring.
    val rotType = if (hasSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)) Sensor.TYPE_GAME_ROTATION_VECTOR else Sensor.TYPE_ROTATION_VECTOR
    val rot by rememberSensor(rotType, SensorManager.SENSOR_DELAY_GAME)
    val matrix = FloatArray(9).also { m -> rot?.let { SensorManager.getRotationMatrixFromVector(m, it.values) } }
    val haveRot = rot != null
    var mode by rememberSaveable { mutableIntStateOf(0) }   // 0 = floor shapes (lengths, perimeter, area), 1 = height of something
    val points = remember { mutableStateListOf<FloorPoint>() }
    var closed by remember { mutableStateOf(false) }
    var topHeight by remember { mutableStateOf<Float?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    fun fmt(m: Float) = if (metric) (if (m < 1f) "%.0f cm".format(m * 100) else if (m < 10f) "%.2f m".format(m) else "%.1f m".format(m)) else { val inch = m / .0254f; if (inch < 12f) "%.1f in".format(inch) else "%d ft %d in".format((inch / 12).toInt(), (inch % 12).roundToInt()) }
    fun fmtArea(a: Float) = if (metric) "%.2f m²".format(a) else "%.1f ft²".format(a * 10.7639f)
    /** A measurement with its likely error, or a plain refusal when the error swamps it. */
    fun est(v: Float, err: Float) = if (RulerMath.unreliable(v, err)) "Can't measure reliably" else "≈ ${fmt(v)} ± ${fmt(err)}"
    var topErr by remember { mutableStateOf<Float?>(null) }
    // What the ruler used at each tap, to compare against a tape when something measures wrong.
    val tapLog = remember { mutableStateListOf<String>() }

    /** Where the ray through screen position (u, v) in [-1, 1] (right, up) meets the floor, or null when it points above it. */
    fun floorHit(u: Float, v: Float): FloorPoint? {
        if (!haveRot || eyeM <= 0f) return null
        val dx = u * tanW; val dy = v * tanH; val dz = -1f
        val wx = matrix[0] * dx + matrix[1] * dy + matrix[2] * dz
        val wy = matrix[3] * dx + matrix[4] * dy + matrix[5] * dz
        val wz = matrix[6] * dx + matrix[7] * dy + matrix[8] * dz
        // Aimed closer than about 12 degrees below level, a tiny angle error becomes metres of distance, so it is not measured.
        if (wz > -.2f) return null
        val t = eyeM / -wz
        return FloorPoint(wx * t, wy * t)
    }
    /** Where a floor point shows on the screen (in [-1, 1]), or null when it is behind the camera. */
    fun project(pt: FloorPoint, atHeight: Float = 0f): Offset? {
        val wx = pt.east; val wy = pt.north; val wz = atHeight - eyeM
        val px = matrix[0] * wx + matrix[3] * wy + matrix[6] * wz
        val py = matrix[1] * wx + matrix[4] * wy + matrix[7] * wz
        val pz = matrix[2] * wx + matrix[5] * wy + matrix[8] * wz
        if (pz > -.05f) return null
        return Offset(px / -pz / tanW, py / -pz / tanH)
    }
    fun dist(a: FloorPoint, b: FloorPoint) = hypot(a.east - b.east, a.north - b.north)
    fun addPoint(u: Float, v: Float) {
        if (closed) return
        val hit = floorHit(u, v)
        if (hit == null) { message = if (eyeM <= 0f) "Enter your phone's height below first." else "Too far to measure: tilt the phone down more, at the floor, to place a point."; return }
        message = null
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val lookDeg = Math.toDegrees(asin(matrix[8].coerceIn(-1f, 1f).toDouble()))
        val d = hypot(hit.east, hit.north)
        tapLog += "tap u=%.2f v=%.2f fov=%.1fx%.1f deg aimed=%.1f deg down height=%.3f m (typed x correction %.3f) sensor=%s -> %.3f m away ±%.3f".format(
            u, v, Math.toDegrees(atan(tanW.toDouble())) * 2, Math.toDegrees(atan(tanH.toDouble())) * 2, lookDeg, eyeM, calib,
            if (rotType == Sensor.TYPE_GAME_ROTATION_VECTOR) "game" else "rotation", d, RulerMath.pointError(eyeM, d))
        if (tapLog.size > 60) tapLog.removeAt(0)
        if (needCal) { if (points.size >= 2) points.clear(); points.add(hit); return }
        if (mode == 2) { points.clear(); points.add(hit); return }
        if (mode == 1) {
            // Height mode: the first point is where the object meets the floor, the second aims at its top.
            if (points.isEmpty() || points.size >= 2) { points.clear(); topHeight = null; topErr = null; points.add(hit) }
            return
        }
        if (points.size > 2 && dist(hit, points.first()) < .08f) { closed = true; return }
        points.add(hit)
    }
    // A tap must use the newest sensor reading, not the one from when the gesture handler started.
    val tapAdd = rememberUpdatedState<(Float, Float) -> Unit>({ u, v -> addPoint(u, v) })
    val total = points.zipWithNext { a, b -> dist(a, b) }.sum()
    val perimeter = if (closed && points.size > 2) total + dist(points.last(), points.first()) else null
    val area = if (closed && points.size > 2) abs(points.indices.sumOf { i -> val a = points[i]; val b = points[(i + 1) % points.size]; (a.east.toDouble() * b.north - b.east.toDouble() * a.north) }).toFloat() / 2f else null
    val live = floorHit(0f, 0f)
    val shaky = remember { java.util.ArrayDeque<Float>() }
    SideEffect { live?.let { shaky.addLast(it.east + it.north); while (shaky.size > 12) shaky.removeFirst() } }

    LaunchedEffect(needCal) { if (needCal) { calStep = 0; mode = 0; points.clear(); closed = false; topHeight = null } }
    if (needCal) {
        val step = if (calStep < 2) calStep else 2 + points.size.coerceAtMost(2)
        val unitLong = if (metric) "1 metre" else "3 feet"
        Panel(title = (if (calibrated) "Calibrate again" else "Calibrate before measuring") + ": step ${step + 1} of 5",
            footer = if (step == 0) "Every phone's lens and motion sensor are a little different, so the ruler is checked against a real length once. It takes a minute and is kept for next time." else null) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LinearProgressIndicator(progress = { (step + 1) / 5f }, Modifier.fillMaxWidth())
                when (step) {
                    0 -> {
                        Text("Type the height you hold the phone at", style = MaterialTheme.typography.titleMedium)
                        Text("Measure from the floor to the phone as you hold it (about your eye level less ${if (metric) "10 cm" else "4 in"}).", style = MaterialTheme.typography.bodyMedium)
                        OutlinedTextField(heightText, { v -> heightText = v.filter { it.isDigit() || it == '.' }; prefs(context).edit().putString("eye", heightText).apply(); points.clear(); closed = false; topHeight = null },
                            Modifier.fillMaxWidth(), label = { Text(if (metric) "Height in centimetres" else "Height in inches") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    }
                    1 -> {
                        Text("Lay something of known length on the floor", style = MaterialTheme.typography.titleMedium)
                        Text("At least $unitLong long, flat on the floor, starting just in front of your feet and pointing away from you. A tape measure pulled out works best; a rug or door mat does too.", style = MaterialTheme.typography.bodyMedium)
                    }
                    2 -> {
                        Text("Aim at one end", style = MaterialTheme.typography.titleMedium)
                        Text("Hold the phone at the height you typed, put the cross on the near end of it, and tap Add point.", style = MaterialTheme.typography.bodyMedium)
                    }
                    3 -> {
                        Text("Now aim at the other end", style = MaterialTheme.typography.titleMedium)
                        Text("Put the cross on the far end and tap Add point again.", style = MaterialTheme.typography.bodyMedium)
                    }
                    else -> {
                        Text("Type its real length", style = MaterialTheme.typography.titleMedium)
                        Text("Enter the length you know it to be, below, and tap Save.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (step in 1..2) WButton("Back", { calStep = step - 1 }, Modifier.weight(1f), kind = ButtonKind.Secondary)
                    if (step >= 3) WButton("Start the steps again", { points.clear(); calStep = 2 }, Modifier.weight(1f), kind = ButtonKind.Secondary)
                    if (step <= 1) WButton("Next", { calStep = step + 1 }, Modifier.weight(1f), kind = ButtonKind.Primary, enabled = step == 1 || (heightText.toFloatOrNull() ?: 0f) > 0f)
                    if (calibrated && step <= 2) WButton("Cancel", { calibrating = false; points.clear(); message = null }, Modifier.weight(1f), kind = ButtonKind.Plain)
                }
            }
        }
    } else Segmented(listOf("Shapes", "Height", "Distance"), mode, Modifier.fillMaxWidth()) { mode = it; points.clear(); closed = false; topHeight = null; message = null }
    Panel {
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(14.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
            if (!granted) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(20.dp)) {
                    Text("The camera ruler uses the camera to aim. Nothing is recorded or kept.", color = Color.White, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp)); WButton("Allow camera", { ask.launch(Manifest.permission.CAMERA) }, kind = ButtonKind.Primary)
                }
            } else {
                CameraPreview(Modifier.fillMaxSize(), onFov = { fov = it })
                Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures { o -> tapAdd.value(o.x / size.width * 2f - 1f, 1f - o.y / size.height * 2f) }
                }) {
                    val w = size.width; val h = size.height
                    fun scr(o: Offset) = Offset((o.x + 1f) / 2f * w, (1f - o.y) / 2f * h)
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textAlign = android.graphics.Paint.Align.CENTER; textSize = 15.sp.toPx(); typeface = android.graphics.Typeface.DEFAULT_BOLD }
                    fun label(text: String, at: Offset) {
                        val tw = paint.measureText(text)
                        drawRoundRect(Color(0xB0000000), Offset(at.x - tw / 2 - 8f, at.y - paint.textSize), Size(tw + 16f, paint.textSize * 1.5f), CornerRadius(10f))
                        paint.color = android.graphics.Color.WHITE; drawContext.canvas.nativeCanvas.drawText(text, at.x, at.y + paint.textSize * .2f, paint)
                    }
                    val accent = Color(0xFF4FD1FF)
                    val screenPts = points.map { project(it)?.let(::scr) }
                    val liveS = live?.let { project(it)?.let(::scr) }
                    // The finished segments, each with its length.
                    for (i in 0 until points.size - 1) {
                        val a = screenPts[i]; val b = screenPts[i + 1]
                        if (a != null && b != null) { drawLine(Color.Black.copy(.5f), a, b, 9f, StrokeCap.Round); drawLine(accent, a, b, 5f, StrokeCap.Round); if (mode == 0) label(fmt(dist(points[i], points[i + 1])), Offset((a.x + b.x) / 2, (a.y + b.y) / 2 - 20f)) }
                    }
                    // The line that follows the crosshair from the last point, so you see where the next one will fall.
                    val last = screenPts.lastOrNull()
                    if (!closed && last != null && liveS != null && live != null && (mode == 0 || points.size == 1)) {
                        drawLine(Color.White.copy(.9f), last, liveS, 4f, StrokeCap.Round, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(18f, 12f)))
                        if (mode == 0) label(fmt(dist(points.last(), live)), Offset((last.x + liveS.x) / 2, (last.y + liveS.y) / 2 - 20f))
                    }
                    if (closed && points.size > 2) {
                        val a = screenPts.last(); val b = screenPts.first()
                        if (a != null && b != null) { drawLine(Color.Black.copy(.5f), a, b, 9f, StrokeCap.Round); drawLine(accent, a, b, 5f, StrokeCap.Round); label(fmt(dist(points.last(), points.first())), Offset((a.x + b.x) / 2, (a.y + b.y) / 2 - 20f)) }
                        val vis = screenPts.filterNotNull()
                        if (vis.size == points.size) drawPath(Path().apply { moveTo(vis[0].x, vis[0].y); vis.drop(1).forEach { lineTo(it.x, it.y) }; close() }, accent.copy(.22f))
                    }
                    screenPts.forEachIndexed { i, s -> if (s != null) { drawCircle(Color.White, 15f, s); drawCircle(if (i == 0) Color(0xFFE5483C) else accent, 10f, s) } }
                    // Crosshair
                    val c = Offset(w / 2, h / 2); val r = size.minDimension * .05f
                    drawCircle(Color.White, r, c, style = Stroke(4f)); drawCircle(Color(0xFFE5483C), 6f, c)
                    drawLine(Color.White, Offset(c.x - r * 2.2f, c.y), Offset(c.x - r * 1.2f, c.y), 4f); drawLine(Color.White, Offset(c.x + r * 1.2f, c.y), Offset(c.x + r * 2.2f, c.y), 4f)
                    drawLine(Color.White, Offset(c.x, c.y - r * 2.2f), Offset(c.x, c.y - r * 1.2f), 4f); drawLine(Color.White, Offset(c.x, c.y + r * 1.2f), Offset(c.x, c.y + r * 2.2f), 4f)
                    // How far the crosshair is from you along the floor.
                    if (live != null) label(fmt(hypot(live.east, live.north)) + " away", Offset(c.x, c.y + r * 4.5f)) else if (haveRot && eyeM > 0f) label("Tilt the phone down to the floor", Offset(c.x, c.y + r * 4.5f))
                }
                val guide = when {
                    !haveRot -> "This phone has no motion sensor for measuring."
                    needCal && calStep < 2 -> "Follow the steps above first"
                    needCal && points.isEmpty() -> "Calibrating: aim at one end of the known length and tap Add point"
                    needCal && points.size == 1 -> "Now aim at the other end and tap Add point"
                    needCal -> "Type its real length below and tap Save"
                    mode == 2 -> "Aim at anything on the floor and read how far away it is. Tap Hold to keep the reading"
                    mode == 1 && points.isEmpty() -> "1. Aim at the spot where the object meets the floor, then tap Add point"
                    mode == 1 && topHeight == null -> "2. Aim the cross at the top of the object, then tap Measure the top"
                    mode == 1 -> "Done. Tap Start again to measure another."
                    points.isEmpty() -> "Aim at a spot on the floor, then tap Add point (or tap the picture)"
                    closed -> "Shape closed: see the area below"
                    else -> "Keep adding points. Tap the first point's spot again, or Close the shape, for area"
                }
                Text(message ?: guide, Modifier.align(Alignment.TopCenter).padding(10.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 6.dp), color = Color.White, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (needCal) {
            WButton("Add point", { addPoint(0f, 0f) }, Modifier.weight(1f), kind = ButtonKind.Primary, enabled = granted && haveRot && points.size < 2 && calStep >= 2)
        } else if (mode == 2) {
            WButton("Hold this distance", { addPoint(0f, 0f) }, Modifier.weight(1f), kind = ButtonKind.Primary, enabled = granted && haveRot)
        } else if (mode == 0) {
            WButton("Add point", { addPoint(0f, 0f) }, Modifier.weight(1f), kind = ButtonKind.Primary, enabled = granted && haveRot && !closed)
            WButton(if (closed) "Reopen" else "Close shape", { if (closed) closed = false else if (points.size > 2) closed = true }, Modifier.weight(1f), kind = ButtonKind.Secondary, enabled = closed || points.size > 2)
        } else {
            WButton("Add point", { addPoint(0f, 0f) }, Modifier.weight(1f), kind = if (points.isEmpty()) ButtonKind.Primary else ButtonKind.Secondary, enabled = granted && haveRot)
            WButton("Measure the top", {
                val base = points.firstOrNull() ?: return@WButton
                val wx = matrix[0] * 0 + matrix[1] * 0 + matrix[2] * -1f; val wy = matrix[3] * 0 + matrix[4] * 0 + matrix[5] * -1f; val wz = matrix[8] * -1f
                val elev = atan2(wz, hypot(wx, wy))
                topHeight = (eyeM + hypot(base.east, base.north) * tan(elev)).coerceAtLeast(0f)
                topErr = RulerMath.heightError(eyeM, hypot(base.east, base.north), elev)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }, Modifier.weight(1f), kind = if (points.isNotEmpty()) ButtonKind.Primary else ButtonKind.Secondary, enabled = granted && points.isNotEmpty())
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        WButton("Undo", { if (closed) closed = false else if (points.isNotEmpty()) points.removeAt(points.lastIndex); topHeight = null }, Modifier.weight(1f), kind = ButtonKind.Plain, enabled = points.isNotEmpty())
        WButton("Start again", { points.clear(); closed = false; topHeight = null; message = null }, Modifier.weight(1f), kind = ButtonKind.Plain, enabled = points.isNotEmpty())
    }
    if (needCal) { if (calStep >= 2 && points.size == 2) Panel(title = "Its real length", footer = "Nothing is measured until this is saved.") {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(knownText, { v -> knownText = v.filter { it.isDigit() || it == '.' } }, Modifier.weight(1f), label = { Text(if (metric) "Real length (cm)" else "Real length (in)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            WButton("Save", {
                val real = (knownText.toFloatOrNull() ?: 0f).let { if (metric) it / 100f else it * .0254f }
                val shown = dist(points[0], points[1])
                val err = RulerMath.lengthError(eyeM, shown, points.map { hypot(it.east, it.north) })
                val ratio = real / shown
                message = when {
                    real < .5f || real > 10f -> "Use something between ${if (metric) "50 cm and 10 m" else "20 in and 30 ft"} long: ${if (metric) "1 to 2 m" else "3 to 6 ft"} is best."
                    err / shown > .1f -> "That was too far away to calibrate well. Start it right at your feet, so you aim steeply down, and try again."
                    ratio !in .5f..2f -> "It measured ${fmt(shown)}, more than twice off. Check the phone height you typed, then try again."
                    else -> null
                }
                if (message != null) { points.clear(); return@WButton }
                calib = (calib * ratio).coerceIn(.5f, 2f)
                prefs(context).edit().putFloat("camScale", calib).putBoolean("camCalibrated", true)
                    .putString("camCalibRef", fmt(real)).putLong("camCalibAt", System.currentTimeMillis()).apply()
                tapLog += "calibrated: measured %.3f m, real %.3f m, correction now x%.3f".format(shown, real, calib)
                calibrated = true; calibrating = false; points.clear(); knownText = ""
                message = "Calibrated (it read ${fmt(shown)}, really ${fmt(real)}). Ready to measure."
            }, kind = ButtonKind.Primary, enabled = points.size == 2 && (knownText.toFloatOrNull() ?: 0f) > 0f)
        }
        if (points.size == 2) Text("The ruler read ${fmt(dist(points[0], points[1]))}.", Modifier.padding(start = 16.dp, bottom = 12.dp), style = MaterialTheme.typography.bodySmall, color = p.secondaryText)
    } } else Panel(title = "Result") {
        if (mode == 2) {
            ListRow("Now", subtitle = "Along the floor to where the cross points", trailing = { Text(live?.let { val d = hypot(it.east, it.north); est(d, RulerMath.pointError(eyeM, d)) } ?: "Aim lower", style = MaterialTheme.typography.titleMedium, color = if (live != null) p.accent else p.secondaryText) })
            PanelDivider(16.dp)
            ListRow("Held", trailing = { Text(points.firstOrNull()?.let { val d = hypot(it.east, it.north); est(d, RulerMath.pointError(eyeM, d)) } ?: "-", style = MaterialTheme.typography.titleMedium, color = if (points.isNotEmpty()) p.accent else p.secondaryText) })
        } else if (mode == 0) {
            ListRow("Points", trailing = { Text("${points.size}", style = MaterialTheme.typography.titleMedium, color = p.accent) })
            PanelDivider(16.dp)
            val reach = points.map { hypot(it.east, it.north) }
            ListRow("Total length", subtitle = "Added up along the segments", trailing = { Text(if (points.size > 1) est(total, RulerMath.lengthError(eyeM, total, reach)) else "-", style = MaterialTheme.typography.titleMedium, color = if (points.size > 1) p.accent else p.secondaryText) })
            PanelDivider(16.dp)
            ListRow("Perimeter", subtitle = "When the shape is closed", trailing = { Text(perimeter?.let { est(it, RulerMath.lengthError(eyeM, it, reach)) } ?: "-", style = MaterialTheme.typography.titleMedium, color = if (perimeter != null) p.accent else p.secondaryText) })
            PanelDivider(16.dp)
            ListRow("Area", subtitle = "Of the floor inside the shape", trailing = { Text(area?.let { a -> val rel = 2f * RulerMath.lengthError(eyeM, perimeter ?: 0f, reach) / (perimeter ?: 1f); if (rel > RulerMath.MAX_REL * 2f) "Can't measure reliably" else "≈ ${fmtArea(a)} ± ${(rel * 100).roundToInt()}%" } ?: "-", style = MaterialTheme.typography.titleMedium, color = if (area != null) p.accent else p.secondaryText) })
        } else {
            val base = points.firstOrNull()
            ListRow("Distance to it", trailing = { Text(base?.let { val d = hypot(it.east, it.north); est(d, RulerMath.pointError(eyeM, d)) } ?: "Add the base point", style = MaterialTheme.typography.titleMedium, color = if (base != null) p.accent else p.secondaryText) })
            PanelDivider(16.dp)
            ListRow("Its height", trailing = { Text(topHeight?.let { est(it, topErr ?: 0f) } ?: if (base == null) "-" else "Measure the top", style = MaterialTheme.typography.titleMedium, color = if (topHeight != null) p.accent else p.secondaryText) })
        }
        PanelDivider(16.dp)
        val look = Math.toDegrees(asin(matrix[8].coerceIn(-1f, 1f).toDouble())).toFloat()
        ListRow("What it is using", subtitle = "Sees %.0f° × %.0f° · aimed %.0f° %s · phone at %s".format(Math.toDegrees(atan(tanW.toDouble())).toFloat() * 2f, Math.toDegrees(atan(tanH.toDouble())).toFloat() * 2f, abs(look), if (look >= 0) "below level" else "above level", fmt(eyeM)),
            trailing = { Text(if (look in 20f..75f) "Good angle" else "Aim lower", color = if (look in 20f..75f) p.secondaryText else Color(0xFFD9822B)) })
        PanelDivider(16.dp)
        val steady = shaky.size > 4 && (shaky.max() - shaky.min()) > .25f
        if (tapLog.isNotEmpty()) {
            ListRow("Copy measurement details", subtitle = "What the ruler used at each of the last ${tapLog.size} taps, to compare with a tape", chevron = true, onClick = {
                val text = "Abacus camera ruler, ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}\n" + tapLog.joinToString("\n")
                context.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Ruler details", text))
                message = "Copied the details of ${tapLog.size} taps"
            })
            PanelDivider(16.dp)
        }
        ListRow("Accuracy", subtitle = if (steady) "Hold the phone steadier for an exact point" else "Every result is an estimate: ± allows for about 1° of tilt error and ${if (metric) "3 cm" else "1 in"} in your height. Points near the horizon get much less certain, so aim steeply down. If a result looks wrong against a tape, use Calibrate again", trailing = { Text(if (steady) "Shaky" else "Steady", color = if (steady) Color(0xFFD9822B) else p.secondaryText) })
    }
    if (!needCal) Panel(title = "Calibration", footer = "Calibrate again if you hold the phone differently, change your phone case, or a result looks wrong against a tape.") {
        val at = prefs(context).getLong("camCalibAt", 0L)
        val ref = prefs(context).getString("camCalibRef", null)
        ListRow("Calibrated", subtitle = (if (ref != null) "Against a $ref length" else "Against a known length") + (if (at > 0) ", " + java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(at)) else "") + ". Correction %+.0f%%".format((calib - 1f) * 100f),
            icon = WonderIcons.Check, tint = Color(0xFF34A853))
        PanelDivider(16.dp)
        ListRow("Calibrate again", chevron = true, onClick = { calibrating = true; message = null })
    }
    Panel(title = "Your phone's height", footer = "Measure from the floor to the phone as you hold it (about your eye level less ${if (metric) "10 cm" else "4 in"}). Every distance depends on this number, and it assumes the floor is level. Keep the phone at the same height while you measure.") {
        OutlinedTextField(heightText, { v -> heightText = v.filter { it.isDigit() || it == '.' }; prefs(context).edit().putString("eye", heightText).apply(); points.clear(); closed = false; topHeight = null },
            Modifier.fillMaxWidth().padding(12.dp), label = { Text(if (metric) "Height in centimetres" else "Height in inches") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
    }
}

/* ------------------------------------------------ compass ------------------------------------------------ */

private fun cardinal(deg: Float) = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[(((deg + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)]

@Composable
private fun Compass() {
    val p = wonderPalette()
    val rot by rememberSensor(Sensor.TYPE_ROTATION_VECTOR, SensorManager.SENSOR_DELAY_UI)
    val mag by rememberSensor(Sensor.TYPE_MAGNETIC_FIELD, SensorManager.SENSOR_DELAY_UI)
    val r = rot ?: return if (!hasSensor(Sensor.TYPE_ROTATION_VECTOR)) Missing("a compass") else Unit
    val m = FloatArray(9); val o = FloatArray(3)
    SensorManager.getRotationMatrixFromVector(m, r.values); SensorManager.getOrientation(m, o)
    val target = ((Math.toDegrees(o[0].toDouble()).toFloat() + 360f) % 360f)
    // Ease the dial round the short way so it glides instead of jittering.
    val heading = rememberEased(target, .15f, angle = true) ?: target
    Panel {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Canvas(Modifier.size(260.dp)) {
                val c = center; val rad = size.minDimension / 2
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFDFDFB), Color(0xFFE6E2D6)), c, rad), rad, c)
                drawCircle(Color.Black.copy(.35f), rad, c, style = Stroke(5f))
                rotate(-heading, c) {
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textAlign = android.graphics.Paint.Align.CENTER; textSize = rad * .16f; typeface = android.graphics.Typeface.DEFAULT_BOLD }
                    for (d in 0 until 360 step 5) {
                        val a = Math.toRadians(d.toDouble()); val inner = if (d % 30 == 0) rad * .82f else rad * .9f
                        drawLine(Color.Black.copy(if (d % 30 == 0) .7f else .35f), Offset(c.x + (sin(a) * inner).toFloat(), c.y - (cos(a) * inner).toFloat()), Offset(c.x + (sin(a) * rad * .96f).toFloat(), c.y - (cos(a) * rad * .96f).toFloat()), if (d % 30 == 0) 4f else 2f)
                    }
                    listOf("N" to 0, "E" to 90, "S" to 180, "W" to 270).forEach { (t, d) ->
                        val a = Math.toRadians(d.toDouble()); paint.color = if (t == "N") android.graphics.Color.rgb(214, 52, 40) else android.graphics.Color.rgb(40, 40, 40)
                        drawContext.canvas.nativeCanvas.drawText(t, c.x + (sin(a) * rad * .64f).toFloat(), c.y - (cos(a) * rad * .64f).toFloat() + paint.textSize * .36f, paint)
                    }
                    val needle = Path().apply { moveTo(c.x, c.y - rad * .5f); lineTo(c.x + rad * .07f, c.y); lineTo(c.x - rad * .07f, c.y); close() }
                    drawPath(needle, Color(0xFFD63428))
                    val tail = Path().apply { moveTo(c.x, c.y + rad * .5f); lineTo(c.x + rad * .07f, c.y); lineTo(c.x - rad * .07f, c.y); close() }
                    drawPath(tail, Color(0xFF555555))
                }
                drawCircle(Color(0xFF333333), rad * .05f, c)
                // The fixed mark at the top shows which way the phone points.
                drawPath(Path().apply { moveTo(c.x, c.y - rad - 2f); lineTo(c.x - 14f, c.y - rad + 26f); lineTo(c.x + 14f, c.y - rad + 26f); close() }, p.accent)
            }
            BigValue("${target.roundToInt() % 360}° ${cardinal(target)}", "Magnetic heading")
            val accuracy = mag?.accuracy ?: r.accuracy
            if (accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW) Text("The compass needs settling: wave the phone in a figure of eight a few times.", color = Color(0xFFD9822B), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            Hint("Hold the phone flat. Keep it away from magnets, speakers and metal for the truest reading.")
        }
    }
}

/* ------------------------------------------------ temperature ------------------------------------------------ */

/** Every sensor on this phone that reports a temperature: the standard air sensor plus any maker's own (an infrared thermometer, a skin or case sensor). */
private fun heatSensors(sm: SensorManager): List<Sensor> = sm.getSensorList(Sensor.TYPE_ALL).filter { s ->
    val n = (s.name + " " + s.stringType + " " + s.vendor).lowercase()
    s.type == Sensor.TYPE_AMBIENT_TEMPERATURE || ("temp" in n || "therm" in n || "infrared" in n) && "compensat" !in n && "uncal" !in n
}.distinctBy { it.name + it.type }

/** True when Android keeps this sensor for the maker's own app (it needs a permission that only that app can hold). */
private fun sensorLocked(context: Context, s: Sensor): Boolean {
    val perm = runCatching { Sensor::class.java.getMethod("getRequiredPermission").invoke(s) as? String }.getOrNull()   // not in the public API; when unreadable the 6 second timeout covers it
    return !perm.isNullOrEmpty() && ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
}

private fun heatSensorLabel(s: Sensor): String {
    val n = (s.name + " " + s.stringType).lowercase()
    return when {
        s.type == Sensor.TYPE_AMBIENT_TEMPERATURE -> "Air"
        "ir" in n.split(' ', '_', '.', '-') || "infrared" in n || "object" in n || "mlx" in n -> "Infrared (point it at something)"
        "skin" in n -> "Phone's skin"
        else -> s.name
    }
}

/** The weather outside, from Open-Meteo (free, no account), for a rough position. Only when you turn it on. */
private data class Outside(val temp: Float, val feels: Float?, val humidity: Float?, val at: Long)

@android.annotation.SuppressLint("MissingPermission")
private fun fetchOutside(c: Context): Outside? {
    val lm = c.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
    val loc = listOf(android.location.LocationManager.FUSED_PROVIDER, android.location.LocationManager.NETWORK_PROVIDER, android.location.LocationManager.GPS_PROVIDER, android.location.LocationManager.PASSIVE_PROVIDER)
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        ?: run {
            // No fix yet: ask once for a fresh coarse one (up to 15 seconds).
            val latch = java.util.concurrent.CountDownLatch(1); var got: android.location.Location? = null
            runCatching { lm.getCurrentLocation(android.location.LocationManager.NETWORK_PROVIDER, null, c.mainExecutor) { got = it; latch.countDown() } }
            latch.await(15, java.util.concurrent.TimeUnit.SECONDS); got
        } ?: return null
    // Two decimals is about a kilometre: plenty for the weather, and no more exact than it needs to be.
    val url = java.net.URL("https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f&current=temperature_2m,apparent_temperature,relative_humidity_2m".format(java.util.Locale.US, loc.latitude, loc.longitude))
    val con = url.openConnection() as java.net.HttpURLConnection
    con.connectTimeout = 15_000; con.readTimeout = 20_000
    return try {
        val cur = org.json.JSONObject(con.inputStream.bufferedReader().readText()).getJSONObject("current")
        Outside(cur.getDouble("temperature_2m").toFloat(), cur.optDouble("apparent_temperature").takeIf { !it.isNaN() }?.toFloat(),
            cur.optDouble("relative_humidity_2m").takeIf { !it.isNaN() }?.toFloat(), System.currentTimeMillis())
    } finally { con.disconnect() }
}

@Composable
private fun Temperature() {
    val p = wonderPalette()
    val context = LocalContext.current
    var fahrenheit by rememberSaveable { mutableStateOf(prefs(context).getBoolean("fahrenheit", java.util.Locale.getDefault().country == "US")) }
    fun t(c: Float) = if (fahrenheit) "%.1f °F".format(c * 9f / 5f + 32f) else "%.1f °C".format(c)
    val sm = remember { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val sensors = remember { heatSensors(sm) }
    // Live readings from every heat sensor. Readings outside what is physically sensible are a glitch (the first one is sometimes junk).
    val readings = remember { mutableStateMapOf<String, Float>() }
    DisposableEffect(sensors) {
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { e.values.firstOrNull()?.takeIf { it in -60f..300f }?.let { readings[e.sensor.name] = it } }
            override fun onAccuracyChanged(sensor: Sensor, a: Int) {}
        }
        sensors.filter { !sensorLocked(context, it) }.forEach { runCatching { sm.registerListener(l, it, SensorManager.SENSOR_DELAY_NORMAL) } }
        onDispose { sm.unregisterListener(l) }
    }
    val humidityRaw by rememberSensor(Sensor.TYPE_RELATIVE_HUMIDITY, SensorManager.SENSOR_DELAY_NORMAL)
    val humidity = humidityRaw?.takeIf { it.values[0] > 0f && it.values[0] <= 100f }
    var battery by remember { mutableStateOf<Float?>(null) }
    var thermal by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (isActive) {
            battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)?.takeIf { it != Int.MIN_VALUE }?.let { it / 10f }
            thermal = (context.getSystemService(Context.POWER_SERVICE) as PowerManager).currentThermalStatus
            delay(2000)
        }
    }
    // Outside air: opt-in, needs a rough location.
    var outsideOn by remember { mutableStateOf(prefs(context).getBoolean("outsideTemp", false)) }
    var located by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { located = it; if (it) { outsideOn = true; prefs(context).edit().putBoolean("outsideTemp", true).apply() } }
    var outside by remember { mutableStateOf<Outside?>(null) }
    var outsideStatus by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(outsideOn, located) {
        if (!outsideOn || !located) return@LaunchedEffect
        while (isActive) {
            outsideStatus = if (outside == null) "Finding your area and the weather there…" else null
            val r = withContext(Dispatchers.IO) { runCatching { fetchOutside(context) } }
            var ok = false
            r.onSuccess { o -> if (o != null) { outside = o; outsideStatus = null; ok = true } else outsideStatus = "Couldn't find where you are. Is Location on?" }
                .onFailure { e -> android.util.Log.w("Abacus", "outside temperature", e); outsideStatus = "Couldn't reach the weather service. Check the connection." }
            // Every 10 minutes; after a failure, try again in half a minute.
            delay(if (ok) 10 * 60_000L else 30_000L)
        }
    }
    val air = sensors.firstOrNull { it.type == Sensor.TYPE_AMBIENT_TEMPERATURE }?.let { readings[it.name] }
    val other = sensors.filter { it.type != Sensor.TYPE_AMBIENT_TEMPERATURE }.firstNotNullOfOrNull { s -> readings[s.name]?.let { s to it } }
    val (main, mainLabel) = when {
        air != null -> air to "Air temperature"
        other != null -> other.second to heatSensorLabel(other.first)
        outside != null -> outside!!.temp to "Outside, where you are"
        else -> battery to "Phone temperature (battery)"
    }
    // Some phones list heat sensors that never report to apps: stop waiting for them after a few seconds and say so.
    var gaveUp by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(6000); gaveUp = true }
    val waiting = sensors.any { !sensorLocked(context, it) } && readings.isEmpty() && !gaveUp
    val searching = waiting || (outsideOn && located && outside == null && outsideStatus?.startsWith("Finding") == true)
    val history = rememberHistory(main, 90)
    Segmented(listOf("°C", "°F"), if (fahrenheit) 1 else 0, Modifier.fillMaxWidth()) { fahrenheit = it == 1; prefs(context).edit().putBoolean("fahrenheit", fahrenheit).apply() }
    val infrared = sensors.firstOrNull { heatSensorLabel(it).startsWith("Infrared") }
    val irReading = infrared?.let { readings[it.name] }
    val irLocked = infrared?.let { sensorLocked(context, it) } ?: false
    // Abacus's own readings come first. Only a point-and-read sensor that really gives Abacus numbers goes at the top;
    // a sensor kept for the maker's app (Pixel Pro) is mentioned at the bottom instead of leading the screen.
    val irWorks = infrared != null && (irReading != null || (!irLocked && !gaveUp))
    if (irWorks) PointThermometer(infrared, irReading, irLocked, gaveUp, ::t)
    Panel {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // A thermometer drawing whose red column follows the reading (from -10 to 50 °C).
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Canvas(Modifier.width(48.dp).height(190.dp)) {
                    val w = size.width; val h = size.height; val bulb = w * .5f
                    drawRoundRect(Color.White, Offset(w * .3f, 0f), Size(w * .4f, h - bulb * 1.4f), CornerRadius(w * .2f))
                    drawRoundRect(Color.Black.copy(.35f), Offset(w * .3f, 0f), Size(w * .4f, h - bulb * 1.4f), CornerRadius(w * .2f), style = Stroke(3f))
                    val f = (((main ?: 20f) + 10f) / 60f).coerceIn(0f, 1f); val top = (h - bulb * 1.4f) * (1f - f)
                    drawRect(Color(0xFFE5483C), Offset(w * .38f, top), Size(w * .24f, h - bulb - top))
                    drawCircle(Color(0xFFE5483C), bulb, Offset(w / 2, h - bulb)); drawCircle(Color.Black.copy(.35f), bulb, Offset(w / 2, h - bulb), style = Stroke(3f))
                }
                Column {
                    Text(main?.let { t(it) } ?: "-", style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold), color = p.text)
                    Text(mainLabel, style = MaterialTheme.typography.titleSmall, color = p.accent)
                    if (humidity != null) Text("Humidity %.0f%%".format(humidity.values[0]), style = MaterialTheme.typography.titleSmall, color = p.text)
                    else if (mainLabel.startsWith("Outside") && outside?.humidity != null) Text("Humidity %.0f%%".format(outside!!.humidity), style = MaterialTheme.typography.titleSmall, color = p.text)
                }
            }
            Trace(history)
            if (searching) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(if (waiting) "Listening to the phone's thermometers (up to 6 seconds)…" else outsideStatus ?: "Looking up the weather…", style = MaterialTheme.typography.bodySmall, color = p.secondaryText)
            }
            if (air == null && other == null && !waiting) Text("This phone's heat sensors don't report to apps, so the number above is " + (if (mainLabel.startsWith("Outside")) "the air outside where you are." else "the phone's own battery temperature, not the room. Turn on Outside below for the air temperature around you."),
                style = MaterialTheme.typography.bodySmall, color = p.secondaryText, textAlign = TextAlign.Center)
        }
    }
    Panel(title = "Outside") {
        if (!outsideOn || !located) ListRow("Show the temperature outside", subtitle = "Uses your rough location (about a kilometre) and the free Open-Meteo weather service. Nothing else is sent", icon = WonderIcons.LocationOn,
            trailing = { WButton("Turn on", { if (located) { outsideOn = true; prefs(context).edit().putBoolean("outsideTemp", true).apply() } else askLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }, kind = ButtonKind.Primary) })
        else {
            val o = outside
            ListRow("Air", subtitle = outsideStatus ?: o?.let { "Updated " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(it.at)) }, trailing = { Text(o?.let { t(it.temp) } ?: "-", color = p.text, style = MaterialTheme.typography.titleMedium) })
            if (o?.feels != null) { PanelDivider(16.dp); ListRow("Feels like", trailing = { Text(t(o.feels), color = p.text) }) }
            if (o?.humidity != null) { PanelDivider(16.dp); ListRow("Humidity", trailing = { Text("%.0f%%".format(o.humidity), color = p.text) }) }
            PanelDivider(16.dp)
            ListRow("Turn off", onClick = { outsideOn = false; outside = null; prefs(context).edit().putBoolean("outsideTemp", false).apply() })
        }
    }
    Panel(title = "Sensors on this phone") {
        if (sensors.isEmpty()) ListRow("No heat sensors shared with apps", subtitle = "Only the battery's temperature is available")
        sensors.forEachIndexed { i, s ->
            if (i > 0) PanelDivider(16.dp)
            ListRow(heatSensorLabel(s), subtitle = s.name + " · " + s.vendor, trailing = { Text(readings[s.name]?.let { t(it) } ?: if (sensorLocked(context, s)) "Maker's app only" else if (gaveUp) "No reading" else "waiting", color = if (readings[s.name] != null) p.text else p.secondaryText) })
        }
        if (sensors.isNotEmpty()) PanelDivider(16.dp)
        ListRow("Battery", trailing = { Text(battery?.let { t(it) } ?: "-", color = p.text) })
        PanelDivider(16.dp)
        ListRow("Heat level", subtitle = "How hot Android thinks the phone is running", trailing = {
            Text(when (thermal) { PowerManager.THERMAL_STATUS_NONE -> "Cool"; PowerManager.THERMAL_STATUS_LIGHT -> "Warm"; PowerManager.THERMAL_STATUS_MODERATE -> "Hot"; PowerManager.THERMAL_STATUS_SEVERE -> "Very hot"; else -> "Too hot" },
                color = if (thermal <= PowerManager.THERMAL_STATUS_LIGHT) Color(0xFF2EAE4E) else Color(0xFFE5483C))
        })
    }
    if (!irWorks) PointThermometer(infrared, irReading, irLocked, gaveUp, ::t)
}

/**
 * Point-and-read, like a kitchen infrared thermometer: the camera shows what you are aiming at and the infrared sensor beside it
 * reads that spot. A normal camera can't see heat, so without such a sensor this explains that instead of showing a made-up number.
 */
@Composable
private fun PointThermometer(sensor: Sensor?, reading: Float?, locked: Boolean, gaveUp: Boolean, t: (Float) -> String) {
    val p = wonderPalette()
    val context = LocalContext.current
    // A sensor that is locked to the maker's app, or that never reports, gets the same honest explanation as having none (never an endless "aim and wait").
    val silent = sensor != null && reading == null && (locked || gaveUp)
    if (sensor == null || silent) {
        // Some phones (Pixel Pro models) have an infrared thermometer that only the maker's own app may read: offer to open that app.
        val pm = context.packageManager
        val maker = remember {
            runCatching {
                pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                    .firstOrNull { it.loadLabel(pm).toString().contains("thermometer", true) && it.activityInfo.packageName != context.packageName }
            }.getOrNull()
        }
        if (maker != null) {
            Panel(title = "Reading the temperature of a thing") {
                ListRow("Optional: open ${maker.loadLabel(pm)}", subtitle = "Everything above is measured by Abacus. The infrared sensor for pointing at an object is locked by Android to ${maker.loadLabel(pm)}: no other app can read it, so for that one thing this opens it", icon = WonderIcons.Thermostat,
                    onClick = { runCatching { context.startActivity(pm.getLaunchIntentForPackage(maker.activityInfo.packageName)) } })
            }
        } else Hint(if (silent) "This phone lists an infrared heat sensor (${sensor!!.name}) but it gives apps no readings, and no thermometer app was found to open instead." else "Pointing at things to read their temperature needs an infrared heat sensor, which this phone doesn't share with apps. Camera thermometers that claim to do it are guessing.")
        return
    }
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var held by remember { mutableStateOf<Float?>(null) }
    val shown = held ?: reading
    Panel(title = "Point at something") {
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(14.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
            if (granted) CameraPreview(Modifier.fillMaxSize())
            else WButton("Show the camera to aim", { ask.launch(Manifest.permission.CAMERA) }, kind = ButtonKind.Primary)
            Canvas(Modifier.fillMaxSize()) {
                val c = center; val r = size.minDimension * .09f
                drawCircle(Color.White, r, c, style = Stroke(4f)); drawCircle(Color(0xFFE5483C), 7f, c)
                for (k in 0 until 4) rotate(k * 90f, c) { drawLine(Color.White, Offset(c.x, c.y - r * 2.2f), Offset(c.x, c.y - r * 1.25f), 4f) }
            }
            Text(shown?.let(t) ?: "Aim and wait…", Modifier.align(Alignment.BottomCenter).padding(12.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xAA000000)).padding(horizontal = 14.dp, vertical = 6.dp),
                color = Color.White, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold))
            if (held != null) Text("Held", Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFE5483C)).padding(horizontal = 8.dp, vertical = 3.dp), color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WButton(if (held == null) "Hold this reading" else "Measure again", { held = if (held == null) reading else null }, Modifier.weight(1f), kind = ButtonKind.Primary, enabled = reading != null || held != null)
        }
        Hint("Hold the phone close, a hand's width or so: the sensor reads a spot that grows wider the further away you are. Shiny metal reads colder than it really is.")
        Spacer(Modifier.height(10.dp))
    }
}

/* ------------------------------------------------ sound ------------------------------------------------ */

private fun soundLabel(db: Float) = when {
    db < 30f -> "Whisper quiet"; db < 45f -> "Quiet room"; db < 60f -> "Normal talking"; db < 75f -> "Busy street"; db < 90f -> "Loud: a hair dryer or traffic"; else -> "Very loud: protect your ears"
}

@SuppressLint("MissingPermission")
@Composable
private fun SoundMeter() {
    val p = wonderPalette()
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var level by remember { mutableStateOf<Float?>(null) }
    var peak by remember { mutableFloatStateOf(0f) }
    var average by remember { mutableStateOf<Float?>(null) }
    var micNote by remember { mutableStateOf<String?>(null) }
    // Every phone's microphone is a little more or less sensitive than Android's rules say; this nudges the reading to match.
    var trim by remember { mutableFloatStateOf(prefs(context).getFloat("soundTrim", 0f)) }
    fun setTrim(v: Float) { trim = v.coerceIn(-30f, 30f); prefs(context).edit().putFloat("soundTrim", trim).apply() }
    var resetAt by remember { mutableIntStateOf(0) }
    if (!granted) {
        Panel {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("The sound meter listens with the microphone while this screen is open. Nothing is recorded or kept.", color = p.text, textAlign = TextAlign.Center)
                WButton("Allow microphone", { ask.launch(Manifest.permission.RECORD_AUDIO) }, kind = ButtonKind.Primary)
            }
        }
        return
    }
    val trimNow by rememberUpdatedState(trim)
    val resetNow by rememberUpdatedState(resetAt)
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val rate = 48000
            val am = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            // The unprocessed input skips the phone's voice tuning, noise cancelling and level control, so it is the honest one to measure with.
            val unprocessed = am.getProperty(android.media.AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
            val size = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
            fun open(src: Int) = runCatching { AudioRecord(src, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size * 2) }.getOrNull()?.takeIf { it.state == AudioRecord.STATE_INITIALIZED }
            var source = if (unprocessed) MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.VOICE_RECOGNITION
            val rec = open(source) ?: run { source = MediaRecorder.AudioSource.VOICE_RECOGNITION; open(source) } ?: return@withContext
            val offset = if (source == MediaRecorder.AudioSource.UNPROCESSED) SoundLevel.OFFSET_UNPROCESSED else SoundLevel.OFFSET_VOICE
            withContext(Dispatchers.Main) { micNote = if (source == MediaRecorder.AudioSource.UNPROCESSED) "Raw microphone, no voice tuning" else "Voice microphone (this phone has no raw input)" }
            val meter = SoundLevel(rate)
            val buf = ShortArray(rate / 20)
            var seenReset = resetNow
            var lastUi = 0L
            try {
                rec.startRecording()
                while (isActive) {
                    val n = rec.read(buf, 0, buf.size); if (n <= 0) continue
                    if (seenReset != resetNow) { seenReset = resetNow; meter.reset() }
                    val db = (meter.feed(buf, n) + offset + trimNow).toFloat().coerceIn(0f, 140f)
                    val avg = meter.average()?.let { (it + offset + trimNow).toFloat().coerceIn(0f, 140f) }
                    // The scene fizzes with the room: louder is more bubbles, rising faster.
                    SceneFeed.waveOn = true; SceneFeed.push(((db - 30f) / 70f).coerceIn(0f, 1f))
                    val now = System.currentTimeMillis()
                    if (now - lastUi >= 100) { lastUi = now; withContext(Dispatchers.Main) { level = db; average = avg; if (db > peak) peak = db } }
                }
            } finally { runCatching { rec.stop() }; rec.release(); SceneFeed.waveOn = false; SceneFeed.amp = 0f }
        }
    }
    val history = rememberHistory(level, 150)
    Panel {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val db = level ?: 0f
            Canvas(Modifier.size(240.dp, 140.dp)) {
                val c = Offset(size.width / 2, size.height * .95f); val r = size.width * .45f
                val zones = listOf(0f to Color(0xFF2EAE4E), 60f to Color(0xFFE8C030), 85f to Color(0xFFE5483C))
                zones.forEachIndexed { i, (from, col) ->
                    val to = zones.getOrNull(i + 1)?.first ?: 120f
                    drawArc(col, 180f + from / 120f * 180f, (to - from) / 120f * 180f, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(22f))
                }
                val a = Math.toRadians((180.0 + db.coerceAtMost(120f) / 120.0 * 180.0))
                drawLine(p.text, c, Offset(c.x + (cos(a) * r * .9f).toFloat(), c.y + (sin(a) * r * .9f).toFloat()), 7f, StrokeCap.Round)
                drawCircle(p.text, 12f, c)
            }
            BigValue(if (level == null) "Listening…" else "${db.roundToInt()} dB", if (level == null) null else soundLabel(db))
            Trace(history, min = 20f, max = 110f)
        }
    }
    Panel {
        ListRow("Loudest", trailing = { Text(if (peak > 0f) "${peak.roundToInt()} dB" else "-", color = p.text) })
        PanelDivider(16.dp)
        ListRow("Average", subtitle = "The steady level with the same total sound energy", trailing = { Text(average?.let { "${it.roundToInt()} dB" } ?: "-", color = p.text) })
    }
    WButton("Start over", { peak = 0f; average = null; resetAt++ }, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
    Panel(title = "Make it match", footer = "If you have a real sound meter, or know a level (a quiet bedroom at night is about 30 dB, a fridge humming about 40, normal talking a metre away about 60), nudge this until the reading agrees. It is kept for next time.") {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WButton("-5", { setTrim(trim - 5f) }, kind = ButtonKind.Plain)
            WButton("-1", { setTrim(trim - 1f) }, kind = ButtonKind.Plain)
            Text(if (trim == 0f) "No change" else "%+.0f dB".format(trim), Modifier.weight(1f), color = p.text, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            WButton("+1", { setTrim(trim + 1f) }, kind = ButtonKind.Plain)
            WButton("+5", { setTrim(trim + 5f) }, kind = ButtonKind.Plain)
        }
        if (trim != 0f) { PanelDivider(16.dp); ListRow("Back to no change", onClick = { setTrim(0f) }) }
    }
    Hint("Readings are in dB(A), the scale real sound meters and hearing guidelines use. " + (micNote?.let { "$it. " } ?: "") + "Keep your hand and the wind off the microphone at the bottom of the phone.")
}

/* ------------------------------------------------ light ------------------------------------------------ */

private fun luxLabel(lux: Float) = when {
    lux < 1f -> "Pitch dark"; lux < 20f -> "Dim, like candlelight"; lux < 150f -> "Living room"; lux < 400f -> "Soft indoor light"; lux < 1000f -> "Good for reading and work"; lux < 5000f -> "Bright office or shade"; lux < 25000f -> "Daylight"; else -> "Direct sunlight"
}

@Composable
private fun LightMeter() {
    val p = wonderPalette()
    val r by rememberSensor(Sensor.TYPE_LIGHT, SensorManager.SENSOR_DELAY_UI)
    if (r == null && !hasSensor(Sensor.TYPE_LIGHT)) return Missing("a light sensor")
    val lux = r?.values?.get(0)
    var peak by remember { mutableFloatStateOf(0f) }
    if (lux != null && lux > peak) peak = lux
    val history = rememberHistory(lux?.let { ln(1f + it) }, 150)
    Panel {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val f = ((ln(1f + (lux ?: 0f)) / ln(40001f))).coerceIn(0f, 1f)
            Canvas(Modifier.size(170.dp)) {
                val c = center; val rad = size.minDimension / 2
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF6C0).copy(alpha = .3f + .7f * f), Color(0xFFFFC23A).copy(alpha = .15f + .6f * f), Color.Transparent), c, rad), rad, c)
                drawCircle(Color(0xFFFFC23A), rad * (.22f + .16f * f), c)
                for (k in 0 until 12) {
                    val a = k * PI / 6; val r1 = rad * (.45f + .05f * f); val r2 = rad * (.55f + .4f * f)
                    drawLine(Color(0xFFFFB020).copy(alpha = .4f + .6f * f), Offset(c.x + (cos(a) * r1).toFloat(), c.y + (sin(a) * r1).toFloat()), Offset(c.x + (cos(a) * r2).toFloat(), c.y + (sin(a) * r2).toFloat()), 7f, StrokeCap.Round)
                }
            }
            BigValue(lux?.let { if (it < 10f) "%.1f lux".format(it) else "%,d lux".format(it.roundToInt()) } ?: "-", lux?.let { luxLabel(it) })
            Trace(history, min = 0f, max = ln(40001f))
        }
    }
    Panel { ListRow("Brightest", trailing = { Text("%,d lux".format(peak.roundToInt()), color = p.text) }) }
    WButton("Start over", { peak = 0f }, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
    Hint("The light sensor sits near the top of the screen. A desk for reading or work wants at least 500 lux; most houseplants like 1,000 or more.")
}

/* ------------------------------------------------ motion ------------------------------------------------ */

@Composable
private fun Motion() {
    val p = wonderPalette()
    val gyro by rememberSensor(Sensor.TYPE_GYROSCOPE)
    val linear by rememberSensor(if (hasSensor(Sensor.TYPE_LINEAR_ACCELERATION)) Sensor.TYPE_LINEAR_ACCELERATION else Sensor.TYPE_ACCELEROMETER)
    var peakG by remember { mutableFloatStateOf(0f) }
    var peakSpin by remember { mutableFloatStateOf(0f) }
    val gForce = linear?.values?.let { v -> sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]) / 9.81f }
    val spin = gyro?.values?.let { v -> Math.toDegrees(sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).toDouble()).toFloat() }
    if (gForce != null && gForce > peakG) peakG = gForce
    if (spin != null && spin > peakSpin) peakSpin = spin
    val gHistory = rememberHistory(gForce, 150)
    val sHistory = rememberHistory(spin, 150)
    Panel(title = "Turning (gyroscope)") {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (gyro == null) Text("This phone doesn't have a gyroscope.", color = p.secondaryText)
            else {
                BigValue("${(spin ?: 0f).roundToInt()}°/s", "%.0f turns a minute".format((spin ?: 0f) / 6f))
                val v = gyro!!.values
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("Tilt forward" to v[0], "Tilt sideways" to v[1], "Spin flat" to v[2]).forEach { (n, x) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("%+.0f°/s".format(Math.toDegrees(x.toDouble())), style = MaterialTheme.typography.titleMedium, color = p.text, fontFamily = FontFamily.Monospace)
                            Text(n, style = MaterialTheme.typography.labelSmall, color = p.secondaryText)
                        }
                    }
                }
                Trace(sHistory, min = 0f)
            }
        }
    }
    Panel(title = "Pushing (g-force)") {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BigValue("%.2f g".format(gForce ?: 0f), "Strongest %.2f g  ·  fastest turn %d°/s".format(peakG, peakSpin.roundToInt()))
            Trace(gHistory, min = 0f)
        }
    }
    WButton("Start over", { peakG = 0f; peakSpin = 0f }, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
    Hint("Try it in a car, on a ride or on a swing: g-force shows how hard you are pushed, without gravity counted.")
}

/* ------------------------------------------------ air pressure ------------------------------------------------ */

@Composable
private fun AirPressure() {
    val p = wonderPalette()
    val context = LocalContext.current
    val r by rememberSensor(Sensor.TYPE_PRESSURE, SensorManager.SENSOR_DELAY_UI)
    if (r == null && !hasSensor(Sensor.TYPE_PRESSURE)) return Missing("an air pressure sensor (barometer)")
    val hpa = r?.values?.get(0)
    val smooth = rememberEased(hpa, .05f)
    val alt = smooth?.let { SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, it) }
    var start by remember { mutableStateOf<Float?>(null) }
    if (start == null && alt != null) start = alt
    val climbed = if (alt != null && start != null) alt - start!! else null
    val metric = java.util.Locale.getDefault().country != "US"
    fun m(v: Float) = if (metric) "%.1f m".format(v) else "%.0f ft".format(v / .3048f)
    val history = rememberHistory(alt, 150)
    Panel {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BigValue(climbed?.let { (if (it >= 0) "+" else "") + m(it) } ?: "-", "Up or down since you started")
            Trace(history)
        }
    }
    Panel {
        ListRow("Air pressure", trailing = { Text(smooth?.let { "%.1f hPa".format(it) } ?: "-", color = p.text) })
        PanelDivider(16.dp)
        ListRow("Height above sea level", subtitle = "A rough guess: the weather moves it by tens of metres", trailing = { Text(alt?.let { m(it) } ?: "-", color = p.text) })
        PanelDivider(16.dp)
        ListRow("Floors", subtitle = "About 3 metres each", trailing = { Text(climbed?.let { "%+.1f".format(it / 3f) } ?: "-", color = p.text) })
    }
    WButton("Start from here", { start = alt }, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
    Hint("Changes in height are much more exact than the height itself: take the stairs and watch the floors count.")
}

/* ------------------------------------------------ magnet ------------------------------------------------ */

@Composable
private fun MagnetFinder() {
    val p = wonderPalette()
    val haptic = LocalHapticFeedback.current
    val r by rememberSensor(Sensor.TYPE_MAGNETIC_FIELD)
    if (r == null && !hasSensor(Sensor.TYPE_MAGNETIC_FIELD)) return Missing("a magnetic sensor")
    val b = r?.values?.let { v -> sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]) }
    var base by remember { mutableStateOf<Float?>(null) }
    if (base == null && b != null) base = b
    val extra = if (b != null && base != null) b - base!! else 0f
    val found = extra > 25f
    LaunchedEffect(found) { if (found) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    val history = rememberHistory(b, 150)
    Panel {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val f = (extra / 200f).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(11.dp)).background(p.accent.copy(alpha = .14f))) {
                Box(Modifier.fillMaxWidth(f.coerceAtLeast(.02f)).fillMaxHeight().clip(RoundedCornerShape(11.dp)).background(if (found) Color(0xFFE5483C) else p.accent))
            }
            BigValue(b?.let { "${it.roundToInt()} µT" } ?: "-", when { b == null -> null; found -> "Something magnetic or metal is close"; else -> "Just the Earth's field" }, if (found) Color(0xFFE5483C) else null)
            Trace(history, min = 0f)
        }
    }
    WButton("Set this spot as normal", { base = b }, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
    Hint("Sweep the top of the phone slowly along a wall to find screws, nails, pipes or wires behind it. It buzzes when it finds one.")
}
