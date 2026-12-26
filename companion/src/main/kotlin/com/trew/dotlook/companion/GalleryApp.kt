package com.trew.dotlook.companion

import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.cap
import com.trew.dotlook.core.day
import com.trew.dotlook.core.pref
import com.trew.dotlook.core.rememberSettings
import com.trew.dotlook.design.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import com.trew.dotlook.core.R as Core

private data class Photo(val uri: Uri, val time: Long, val month: YearMonth)
private val MONO = pref("gallery_mono", false)

private fun photos(c: Context): List<Photo> = buildList {
    val col = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_TAKEN, MediaStore.Images.Media.DATE_ADDED)
    c.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, col, null, null, "COALESCE(${MediaStore.Images.Media.DATE_TAKEN}, ${MediaStore.Images.Media.DATE_ADDED} * 1000) DESC")?.use {
        while (it.moveToNext()) { val t = it.getLong(1).takeIf { t -> t > 0 } ?: (it.getLong(2) * 1000); add(Photo(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, it.getLong(0)), t, YearMonth.from(Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault())))) }
    }
}

/** 32 MB of small pictures, enough for about five screens. */
private val thumbs = object : LruCache<Uri, Bitmap>(32 * 1024 * 1024) { override fun sizeOf(key: Uri, value: Bitmap) = value.byteCount }

@Composable
fun GalleryApp(onBack: () -> Unit) {
    val context = LocalContext.current
    var asking by remember { mutableStateOf(false) }
    var again by remember { mutableIntStateOf(0) }
    // "Only selected photos" counts as not granted here, but the query below still returns the selected ones.
    val granted = onEachResume(asking) { again++; Permission.PHOTOS.granted(it) }
    val list by produceState<List<Photo>?>(null, granted, again) { value = withContext(Dispatchers.IO) { runCatching { photos(context) }.getOrDefault(emptyList()) } }
    var open by rememberSaveable { mutableIntStateOf(-1) }
    val mono by MONO.asState()
    val filter = remember(mono) { if (mono) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null }
    val photos = list.orEmpty()
    if (open in photos.indices) { Viewer(photos, open, filter, { open = -1 }) { again++ }; return }
    DotScreen(stringResource(Core.string.t_gallery), onBack, actions = { val store = rememberSettings(); DotIconButton("palette", stringResource(Core.string.gallery_mono), active = mono) { store.put(MONO, !mono) } }) {
        if (!granted) item { NavRow(stringResource(Permission.PHOTOS.title), stringResource(Permission.PHOTOS.why), "photo", badge = true) { asking = true } }
        if (granted && list?.isEmpty() == true) item { DotEmpty("photo", stringResource(Core.string.gallery_none)) }
        var index = 0
        photos.groupBy { it.month }.forEach { (month, group) ->
            val first = index; index += group.size
            item(key = month.toString()) { SectionTitle(month.format(day("MMMMyyyy")).cap()) }
            val rows = (group.size + 2) / 3
            items(rows, { "$month/$it" }) { r -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (i in r * 3 until r * 3 + 3) Box(Modifier.weight(1f).aspectRatio(1f)) { group.getOrNull(i)?.let { p -> Thumb(p, filter) { open = first + i } } } } }
        }
    }
    if (asking) PermissionDialog(Permission.PHOTOS) { asking = false }
}

@Composable
private fun Thumb(p: Photo, filter: ColorFilter?, onClick: () -> Unit) {
    val context = LocalContext.current
    val bitmap by produceState(thumbs[p.uri], p.uri) { if (value == null) value = withContext(Dispatchers.IO) { runCatching { context.contentResolver.loadThumbnail(p.uri, Size(360, 360), null) }.getOrNull()?.also { thumbs.put(p.uri, it) } } }
    val label = Instant.ofEpochMilli(p.time).atZone(ZoneId.systemDefault()).format(day("dMMMMyyyy"))
    Box(Modifier.fillMaxSize().press(onClick = onClick).clip(RoundedCornerShape(14.dp)).background(Dot.look.raised)) { bitmap?.let { Image(it.asImageBitmap(), label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = filter) } }
}

@Composable
private fun Viewer(photos: List<Photo>, start: Int, filter: ColorFilter?, onBack: () -> Unit, onDeleted: () -> Unit) {
    val context = LocalContext.current
    val pager = rememberPagerState(start) { photos.size }
    var bars by remember { mutableStateOf(true) }
    val delete = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { if (it.resultCode == Activity.RESULT_OK) { onDeleted(); onBack() } }
    BackHandler(onBack = onBack)
    DotTheme(forceDark = true) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), key = { photos.getOrNull(it)?.uri?.toString() ?: it }) { i -> photos.getOrNull(i)?.let { Picture(it.uri, filter) { bars = !bars } } }
            if (bars) Row(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(18.dp).fillMaxWidth(), Arrangement.SpaceBetween) {
                DotIconButton("back", stringResource(Core.string.back), onClick = onBack)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DotIconButton("share", stringResource(Core.string.share)) { photos.getOrNull(pager.currentPage)?.let { context.shareFile(it.uri, "image/*") } }
                    // Android asks the owner itself before a photo is deleted.
                    DotIconButton("trash", stringResource(Core.string.delete)) { photos.getOrNull(pager.currentPage)?.let { delete.launch(IntentSenderRequest.Builder(MediaStore.createTrashRequest(context.contentResolver, listOf(it.uri), true).intentSender).build()) } }
                }
            }
        }
    }
}

@Composable
private fun Picture(uri: Uri, filter: ColorFilter?, onTap: () -> Unit) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, uri) { value = withContext(Dispatchers.IO) { runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ -> // a 200 megapixel photo would not fit into memory
            val s = maxOf(info.size.width, info.size.height) / 3000f; if (s > 1) d.setTargetSize((info.size.width / s).toInt(), (info.size.height / s).toInt())
        }
    }.getOrNull() } }
    var scale by remember { mutableFloatStateOf(1f) }; var move by remember { mutableStateOf(Offset.Zero) }
    val state = rememberTransformableState { zoom, pan, _ -> scale = (scale * zoom).coerceIn(1f, 6f); move = if (scale == 1f) Offset.Zero else move + pan }
    Box(Modifier.fillMaxSize().transformable(state, canPan = { scale > 1f }).pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (scale > 1f) { scale = 1f; move = Offset.Zero } else scale = 2.5f }, onTap = { onTap() }) }, Alignment.Center) {
        bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = move.x; translationY = move.y }, contentScale = ContentScale.Fit, colorFilter = filter) }
    }
}
