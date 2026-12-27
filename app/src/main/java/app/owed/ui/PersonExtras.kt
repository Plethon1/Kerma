package app.owed.ui

import androidx.compose.ui.graphics.PathMeasure
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import app.owed.Contacts
import app.owed.Photos
import app.owed.R
import app.owed.security.AppLock
import app.owed.ui.theme.Owed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

// ---------------------------------------------------------------- shared avatar transition

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalNavVisibility = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** The same avatar flies from the list into the person's header (and back). */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedAvatar(personId: Long): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val vis = LocalNavVisibility.current ?: return this
    return with(shared) { this@sharedAvatar.sharedElement(rememberSharedContentState("avatar-$personId"), vis) }
}

/** A person's photo (if there is one), refreshed whenever photos change. */
@Composable
fun rememberPhoto(personId: Long?): ImageBitmap? {
    val ctx = LocalContext.current
    val rev = Photos.revision.intValue
    val bmp by produceState<ImageBitmap?>(null, personId, rev) {
        value = if (personId == null) null else withContext(Dispatchers.IO) { Photos.load(ctx, personId)?.asImageBitmap() }
    }
    return bmp
}

// ---------------------------------------------------------------- photo menu + cropper

/**
 * The big avatar on a person's screen. Tapping it opens: take photo, choose from gallery,
 * use contact photo (only with Settings → Contacts on), remove. Android's own camera and photo
 * picker are used, so Kerma needs no camera or storage permission and never sees other photos.
 */
@Composable
fun PersonPhoto(personId: Long, name: String, tint: Color, size: Dp, overdue: Boolean, ring: Color) {
    val ctx = LocalContext.current
    val contactsOn = remember { Contacts.isOn(ctx) }
    EditablePhoto(photoKey = personId, size = size, round = true, allowContact = contactsOn) {
        Avatar(name, tint, size = size, overdue = overdue, ring = ring, photoId = personId, modifier = Modifier.sharedAvatar(personId))
    }
}

/** A group's picture: the same menu as a person's photo (no contact option), on a rounded tile. */
@Composable
fun GroupPhoto(groupId: Long, name: String, tint: Color, size: Dp) {
    EditablePhoto(photoKey = -groupId, size = size, round = false, allowContact = false) {
        GroupBadge(name, tint, size, photoKey = -groupId)
    }
}

/** Wraps a picture with the photo menu, the cropper and a ring that sweeps round when a new photo lands. */
@Composable
fun EditablePhoto(photoKey: Long, size: Dp, round: Boolean, allowContact: Boolean, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val c = Owed.colors
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var cropping by remember { mutableStateOf<Bitmap?>(null) }
    val hasPhoto = rememberPhoto(photoKey) != null

    val shot = remember {
        File(ctx.cacheDir, "camera/shot.jpg").also { it.parentFile?.mkdirs() }
    }
    val shotUri = remember { FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", shot) }
    fun open(uri: Uri?) {
        if (uri == null) return
        scope.launch {
            cropping = withContext(Dispatchers.IO) {
                Photos.decode(ctx, uri).also { if (uri == shotUri) shot.delete() } // the camera's copy is not kept
            }
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { open(it) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) open(shotUri) }
    val contact = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) scope.launch { cropping = withContext(Dispatchers.IO) { Contacts.photoOf(ctx, uri) } }
    }
    fun launch(block: () -> Unit) {
        menu = false
        AppLock.expectReturn()
        runCatching(block).onFailure { AppLock.cancelReturn() }
    }

    // a soft ring sweeps round when a new photo lands
    val sweep = remember { Animatable(1f) }
    var lastRev by remember { mutableStateOf(Photos.revision.intValue) }
    LaunchedEffect(Photos.revision.intValue) {
        if (Photos.revision.intValue != lastRev) {
            lastRev = Photos.revision.intValue
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        }
    }

    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.clip(if (round) CircleShape else RoundedCornerShape(size * 0.3f)).clickable { menu = true }) { content() }
        if (sweep.value < 1f) {
            Canvas(Modifier.size(size + 10.dp)) {
                val st = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                val col = c.green.copy(alpha = 1f - sweep.value * 0.6f)
                if (round) {
                    drawArc(col, -90f, 360f * sweep.value, false, style = st)
                } else {
                    // trace the rounded tile's outline
                    val path = Path().apply {
                        addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, this@Canvas.size.width, this@Canvas.size.height,
                            androidx.compose.ui.geometry.CornerRadius(this@Canvas.size.width * 0.3f)))
                    }
                    val m = PathMeasure().apply { setPath(path, false) }
                    val part = Path(); m.getSegment(0f, m.length * sweep.value, part, true)
                    drawPath(part, col, style = st)
                }
            }
        }
        // the menu grows out of the picture
        Box(Modifier.align(Alignment.BottomCenter)) {
            IosMenu(expanded = menu, onDismiss = { menu = false }) {
                MenuChoice(stringResource(R.string.photo_take), false) { launch { camera.launch(shotUri) } }
                MenuChoice(stringResource(R.string.photo_choose), false) {
                    launch { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                }
                if (allowContact) MenuChoice(stringResource(R.string.photo_contact), false) { launch { contact.launch(null) } }
                if (hasPhoto) MenuChoice(stringResource(R.string.photo_remove), false) { menu = false; Photos.delete(ctx, photoKey) }
            }
        }
    }

    cropping?.let { bmp ->
        PhotoCropper(
            bmp,
            onCancel = { cropping = null },
            onDone = { l, t, side ->
                cropping = null
                scope.launch { withContext(Dispatchers.IO) { Photos.save(ctx, photoKey, bmp, l, t, side) } }
            },
        )
    }
}

/** Full-screen cropper: pinch and drag the picture inside the circle. */
@Composable
fun PhotoCropper(bitmap: Bitmap, onCancel: () -> Unit, onDone: (left: Int, top: Int, side: Int) -> Unit) {
    val img = remember(bitmap) { bitmap.asImageBitmap() }
    var zoom by remember { mutableFloatStateOf(1f) }
    var ox by remember { mutableFloatStateOf(0f) }
    var oy by remember { mutableFloatStateOf(0f) }
    var circlePx by remember { mutableFloatStateOf(1f) }
    val w = bitmap.width.toFloat()
    val h = bitmap.height.toFloat()
    fun base() = circlePx / min(w, h)
    fun clamp() {
        val s = base() * zoom
        val mx = max(0f, (w * s - circlePx) / 2f)
        val my = max(0f, (h * s - circlePx) / 2f)
        ox = ox.coerceIn(-mx, mx); oy = oy.coerceIn(-my, my)
    }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, z, _ ->
                            zoom = (zoom * z).coerceIn(1f, 6f)
                            ox += pan.x; oy += pan.y
                            clamp()
                        }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    circlePx = min(size.width, size.height) * 0.78f
                    val s = base() * zoom
                    val dw = w * s
                    val dh = h * s
                    val left = size.width / 2f - dw / 2f + ox
                    val top = size.height / 2f - dh / 2f + oy
                    drawImage(img, dstOffset = IntOffset(left.toInt(), top.toInt()), dstSize = IntSize(dw.toInt(), dh.toInt()))
                    // dim everything outside the circle
                    val hole = Path().apply {
                        fillType = PathFillType.EvenOdd
                        addRect(androidx.compose.ui.geometry.Rect(Offset.Zero, size))
                        addOval(androidx.compose.ui.geometry.Rect(Offset(size.width / 2f - circlePx / 2f, size.height / 2f - circlePx / 2f), Size(circlePx, circlePx)))
                    }
                    drawPath(hole, Color.Black.copy(alpha = 0.6f))
                    drawCircle(Color.White.copy(alpha = 0.8f), radius = circlePx / 2f, style = Stroke(1.5.dp.toPx()))
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.cancel), color = Color.White, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.clickable(onClick = onCancel))
                Text(
                    stringResource(R.string.photo_use),
                    color = Color.Black,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .clickable {
                            val s = base() * zoom
                            val side = (circlePx / s).toInt()
                            val cx = w / 2f - ox / s
                            val cy = h / 2f - oy / s
                            onDone((cx - side / 2f).toInt(), (cy - side / 2f).toInt(), side)
                        }
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
