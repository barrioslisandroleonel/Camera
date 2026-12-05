package com.example.ui.gallery

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RawOn
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import com.example.core.StorageManager
import com.example.domain.model.GalleryCategory
import com.example.domain.model.GallerySortOrder
import com.example.gallery.GalleryAndSettingsViewModel
import com.example.ui.common.ProHardwarePill
import com.example.ui.common.ProStudioButton
import com.example.ui.common.ProTelemetryPill
import com.example.ui.common.formatDurationLabel
import com.example.ui.common.rememberVideoThumbnail
import com.example.ui.theme.AmberPro
import com.example.ui.theme.BezelHairline
import com.example.ui.theme.CinemaRecRed
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldFocus
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PanelGlassStrong
import com.example.ui.theme.SapphireBlue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryScreen(
    viewModel: GalleryAndSettingsViewModel,
    onOpenInEditor: (Uri, Uri?) -> Unit,
    onOpenInAiStudio: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val media by viewModel.filteredMedia.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()

    var showSortMenu by remember { mutableStateOf(false) }
    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf("") }
    var showBatchAlbumMenu by remember { mutableStateOf(false) }
    var showDetailAlbumMenu by remember { mutableStateOf(false) }
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }
    var zoomedPreviewUri by remember { mutableStateOf<Uri?>(null) }

    val multiImportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importFromPhotoPicker(uris)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Pro Media Vault Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    "BÓVEDA MULTIMEDIA",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily, letterSpacing = 1.sp),
                    color = SapphireBlue,
                    fontSize = 9.sp
                )
                Text("Galería Inteligente Pro", style = MaterialTheme.typography.titleMedium)
            }
            Row {
                IconButton(
                    onClick = { multiImportPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                    modifier = Modifier.testTag("gallery_import_button")
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Importar del teléfono")
                }
                IconButton(
                    onClick = { showCreateAlbumDialog = true },
                    modifier = Modifier.testTag("gallery_new_album_button")
                ) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = "Crear álbum")
                }
                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.Default.Sort, contentDescription = "Ordenar")
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        GallerySortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = { Text(order.label) },
                                onClick = {
                                    viewModel.setSortOrder(order)
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // Collection Telemetry Bar
        val rawCount = media.count { it.isRaw }
        val aiCount = media.count { it.isAiEnhanced }
        val videoCount = media.count { it.isVideo }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ProTelemetryPill(label = "ELEMENTOS", value = "${media.size}", accentColor = Color.White)
            if (rawCount > 0) ProTelemetryPill(label = "RAW", value = "$rawCount", accentColor = AmberPro)
            if (aiCount > 0) ProTelemetryPill(label = "IA", value = "$aiCount", accentColor = ElectricViolet)
            if (videoCount > 0) ProTelemetryPill(label = "VÍDEO", value = "$videoCount", accentColor = CinemaRecRed)
            ProTelemetryPill(label = "ORDEN", value = filterState.sortOrder.label.uppercase(), accentColor = SapphireBlue)
        }

        OutlinedTextField(
            value = filterState.searchQuery,
            onValueChange = viewModel::setSearchQuery,
            placeholder = { Text("Buscar por nombre, modo de disparo o álbum...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (filterState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.setSearchQuery("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp)
        )

        // Category Hardware Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            GalleryCategory.entries.forEach { cat ->
                ProHardwarePill(
                    label = cat.label,
                    icon = categoryIconFor(cat),
                    selected = filterState.category == cat,
                    onClick = { viewModel.setCategory(cat) },
                    accentColor = if (cat == GalleryCategory.TRASH) CrimsonAlert else ElectricViolet
                )
            }
        }

        if (filterState.category == GalleryCategory.ALBUMS && albums.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ProHardwarePill(
                    label = "Todos los álbumes",
                    selected = filterState.selectedAlbumFilter == null,
                    onClick = { viewModel.setAlbumFilter(null) },
                    accentColor = SapphireBlue
                )
                albums.forEach { album ->
                    ProHardwarePill(
                        label = album.name,
                        icon = Icons.Default.Folder,
                        selected = filterState.selectedAlbumFilter == album.name,
                        onClick = { viewModel.setAlbumFilter(album.name) },
                        accentColor = SapphireBlue
                    )
                }
            }
        }

        if (filterState.category == GalleryCategory.TRASH && media.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProTelemetryPill(label = "PAPELERA", value = "${media.size} ARCHIVOS", dotColor = CrimsonAlert, accentColor = CrimsonAlert)
                ProStudioButton(
                    text = "Vaciar papelera",
                    icon = Icons.Default.Delete,
                    isDanger = true,
                    onClick = { showEmptyTrashConfirm = true }
                )
            }
        }

        // Batch Multi-Select Action Deck
        if (filterState.selectedIds.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ElectricViolet.copy(alpha = 0.22f))
                    .border(0.75.dp, ElectricViolet.copy(alpha = 0.5f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProTelemetryPill(
                    label = "SELECCIÓN",
                    value = "${filterState.selectedIds.size}",
                    dotColor = SapphireBlue,
                    accentColor = Color.White
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.selectAll(media.map { it.id }) }) {
                        Icon(Icons.Default.SelectAll, contentDescription = "Seleccionar todo")
                    }
                    IconButton(onClick = { viewModel.toggleSelectedFavorite(media) }) {
                        Icon(Icons.Default.Favorite, contentDescription = "Alternar favoritos", tint = CrimsonAlert)
                    }
                    if (albums.isNotEmpty()) {
                        Box {
                            IconButton(onClick = { showBatchAlbumMenu = true }) {
                                Icon(Icons.Default.DriveFileMove, contentDescription = "Mover a álbum")
                            }
                            DropdownMenu(expanded = showBatchAlbumMenu, onDismissRequest = { showBatchAlbumMenu = false }) {
                                albums.forEach { album ->
                                    DropdownMenuItem(
                                        text = { Text("Mover a ${album.name}") },
                                        onClick = {
                                            viewModel.moveSelectedToAlbum(album.name)
                                            showBatchAlbumMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    IconButton(onClick = { viewModel.moveSelectedToTrash() }) {
                        Icon(Icons.Default.Delete, contentDescription = "Mover a papelera", tint = CrimsonAlert)
                    }
                    TextButton(onClick = { viewModel.clearSelection() }) { Text("Cancelar") }
                }
            }
        }

        if (media.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .padding(24.dp)
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(20.dp))
                        .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                        .padding(24.dp)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(52.dp))
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Sin elementos en ${filterState.category.label}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Captura fotos/vídeos con Lumina Camera o importa archivos desde tu teléfono.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    ProStudioButton(
                        text = "Importar del Dispositivo",
                        icon = Icons.Default.AddPhotoAlternate,
                        isPrimary = true,
                        onClick = { multiImportPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(media, key = { it.id }) { item ->
                    val isSelected = item.id in filterState.selectedIds
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (isSelected) 2.2.dp else 0.75.dp,
                                color = if (isSelected) SapphireBlue else Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .combinedClickable(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (filterState.selectedIds.isNotEmpty()) {
                                        viewModel.toggleSelection(item.id)
                                    } else {
                                        viewModel.inspectItem(item)
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.toggleSelection(item.id)
                                }
                            )
                    ) {
                        if (item.isVideo) {
                            val videoThumb = rememberVideoThumbnail(item.uriString)
                            if (videoThumb != null) {
                                Image(
                                    bitmap = videoThumb.asImageBitmap(),
                                    contentDescription = item.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFF141824), Color(0xFF0A0C12))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .background(PanelGlassStrong, CircleShape)
                                            .border(0.75.dp, BezelHairline, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.9f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            Image(
                                painter = rememberAsyncImagePainter(Uri.parse(item.uriString)),
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        // Subtle bottom gradient scrim for legible micro-badges
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(28.dp)
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB8000000))))
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(5.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (item.isVideo) {
                                Row(
                                    modifier = Modifier
                                        .background(PanelGlassStrong, RoundedCornerShape(5.dp))
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Videocam,
                                        contentDescription = "Vídeo",
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    if (item.durationMs > 0L) {
                                        Text(
                                            text = formatDurationLabel(item.durationMs),
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                            if (item.isAiEnhanced) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = "IA",
                                    tint = SapphireBlue,
                                    modifier = Modifier.size(18.dp).background(PanelGlassStrong, RoundedCornerShape(5.dp)).padding(2.dp)
                                )
                            }
                            if (item.isRaw) {
                                Text(
                                    "RAW",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = AmberPro,
                                    modifier = Modifier.background(PanelGlassStrong, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Text(
                            text = item.captureMode,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 8.sp,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(5.dp)
                        )
                        if (item.isFavorite) {
                            Icon(
                                Icons.Default.Favorite,
                                contentDescription = "Favorito",
                                tint = CrimsonAlert,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp).size(15.dp)
                            )
                        }
                        if (isSelected) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "Seleccionado",
                                tint = SapphireBlue,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(5.dp)
                                    .size(20.dp)
                                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                            )
                        }
                    }
                }
            }
        }
    }

    // Pro EXIF & Telemetry Detail Inspector Dialog
    filterState.inspectedItem?.let { item ->
        val exif = filterState.inspectedExif
        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(item.createdAtMillis))
        AlertDialog(
            onDismissRequest = { viewModel.inspectItem(null) },
            title = {
                Column {
                    Text(
                        "INSPECTOR EXIF / CAPTURA",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily, letterSpacing = 0.9.sp),
                        color = SapphireBlue
                    )
                    Text(item.displayName, maxLines = 1, style = MaterialTheme.typography.titleMedium)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (item.isVideo) {
                        val videoThumb = rememberVideoThumbnail(item.uriString)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(164.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0A0D14))
                                .border(0.8.dp, BezelHairline, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (videoThumb != null) {
                                Image(
                                    bitmap = videoThumb.asImageBitmap(),
                                    contentDescription = "Vista previa de vídeo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.28f))
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(PanelGlassStrong, CircleShape)
                                        .border(1.dp, BezelHairline, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Vista previa de vídeo",
                                        tint = SapphireBlue,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Text(
                                    text = if (item.durationMs > 0L) {
                                        "VÍDEO • ${formatDurationLabel(item.durationMs)}"
                                    } else {
                                        "VÍDEO DIGITAL (${item.width}×${item.height})"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = Color.White,
                                    modifier = Modifier
                                        .background(PanelGlassStrong, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black)
                                .clickable { zoomedPreviewUri = Uri.parse(item.uriString) }
                        ) {
                            Image(
                                painter = rememberAsyncImagePainter(Uri.parse(item.uriString)),
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                            Text(
                                text = "Tocar para zoom",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = Color.White,
                                fontSize = 9.sp,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .background(PanelGlassStrong, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProTelemetryPill(label = "MODO", value = item.captureMode, accentColor = AmberPro)
                        ProTelemetryPill(label = "RES", value = "${item.width}×${item.height}", accentColor = Color.White)
                        ProTelemetryPill(label = "PESO", value = "${(item.sizeBytes / 1024).coerceAtLeast(1)} KB", accentColor = SapphireBlue)
                    }
                    if (exif != null && (exif.iso != null || exif.shutterSpeed != null || exif.aperture != null || exif.focalLength != null)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            exif.iso?.let { ProTelemetryPill(label = "ISO", value = it, accentColor = EmeraldFocus) }
                            exif.shutterSpeed?.let { ProTelemetryPill(label = "S", value = it, accentColor = EmeraldFocus) }
                            exif.aperture?.let { ProTelemetryPill(label = "F", value = it, accentColor = EmeraldFocus) }
                            exif.focalLength?.let { ProTelemetryPill(label = "MM", value = it, accentColor = EmeraldFocus) }
                        }
                    }
                    Text("Fecha: $dateStr • Álbum: ${item.albumName}", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = { viewModel.toggleFavorite(item) }) {
                            Icon(
                                if (item.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorito",
                                tint = if (item.isFavorite) CrimsonAlert else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = {
                            val shareUri = StorageManager.toShareableUri(context, Uri.parse(item.uriString))
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = item.mimeType
                                putExtra(Intent.EXTRA_STREAM, shareUri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Compartir"))
                        }) {
                            Icon(Icons.Default.Share, contentDescription = "Compartir")
                        }
                        if (albums.isNotEmpty()) {
                            Box {
                                IconButton(onClick = { showDetailAlbumMenu = true }) {
                                    Icon(Icons.Default.DriveFileMove, contentDescription = "Mover a álbum")
                                }
                                DropdownMenu(expanded = showDetailAlbumMenu, onDismissRequest = { showDetailAlbumMenu = false }) {
                                    albums.forEach { album ->
                                        DropdownMenuItem(
                                            text = { Text(album.name) },
                                            onClick = {
                                                viewModel.assignItemToAlbum(item.id, album.name)
                                                showDetailAlbumMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        if (item.isTrashed) {
                            IconButton(onClick = {
                                viewModel.restoreFromTrash(item.id)
                                viewModel.inspectItem(null)
                            }) {
                                Icon(Icons.Default.RestoreFromTrash, contentDescription = "Restaurar")
                            }
                            IconButton(onClick = {
                                viewModel.deleteForever(item.id)
                                viewModel.inspectItem(null)
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Eliminar definitivo", tint = CrimsonAlert)
                            }
                        } else {
                            IconButton(onClick = {
                                viewModel.moveItemToTrash(item.id)
                                viewModel.inspectItem(null)
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Mover a papelera", tint = CrimsonAlert)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (item.isVideo) {
                    ProStudioButton(
                        text = "Reproducir Vídeo",
                        icon = Icons.Default.PlayArrow,
                        isPrimary = true,
                        onClick = {
                            val playUri = StorageManager.toShareableUri(context, Uri.parse(item.uriString))
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(playUri, item.mimeType)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(intent, "Reproducir vídeo"))
                            }
                        }
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProStudioButton(
                            text = "AI Studio",
                            icon = Icons.Default.AutoAwesome,
                            onClick = {
                                viewModel.inspectItem(null)
                                onOpenInAiStudio(Uri.parse(item.uriString))
                            }
                        )
                        ProStudioButton(
                            text = "Editar",
                            icon = Icons.Default.Edit,
                            isPrimary = true,
                            onClick = {
                                viewModel.inspectItem(null)
                                onOpenInEditor(Uri.parse(item.uriString), item.originalUriString?.let(Uri::parse))
                            }
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.inspectItem(null) }) { Text("Cerrar") }
            }
        )
    }

    if (showCreateAlbumDialog) {
        AlertDialog(
            onDismissRequest = { showCreateAlbumDialog = false },
            title = { Text("Crear nuevo álbum") },
            text = {
                OutlinedTextField(value = newAlbumName, onValueChange = { newAlbumName = it }, label = { Text("Nombre del álbum") })
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.createAlbum(newAlbumName)
                    newAlbumName = ""
                    showCreateAlbumDialog = false
                }) { Text("Crear") }
            },
            dismissButton = { TextButton(onClick = { showCreateAlbumDialog = false }) { Text("Cancelar") } }
        )
    }

    if (showEmptyTrashConfirm) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashConfirm = false },
            title = { Text("Vaciar papelera") },
            text = { Text("¿Eliminar permanentemente los ${media.size} elementos en la papelera?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                    onClick = {
                        viewModel.emptyTrash(media.map { it.id })
                        showEmptyTrashConfirm = false
                    }
                ) { Text("Eliminar todo") }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashConfirm = false }) { Text("Cancelar") }
            }
        )
    }

    if (zoomedPreviewUri != null) {
        Dialog(
            onDismissRequest = { zoomedPreviewUri = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            var scale by remember { mutableFloatStateOf(1f) }
            var offsetX by remember { mutableFloatStateOf(0f) }
            var offsetY by remember { mutableFloatStateOf(0f) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 4.5f)
                            scale = nextScale
                            if (nextScale > 1f) {
                                offsetX += pan.x
                                offsetY += pan.y
                            } else {
                                offsetX = 0f
                                offsetY = 0f
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offsetX = 0f
                                    offsetY = 0f
                                } else {
                                    scale = 2.5f
                                }
                            }
                        )
                    }
            ) {
                Image(
                    painter = rememberAsyncImagePainter(zoomedPreviewUri),
                    contentDescription = "Vista ampliada",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offsetX,
                            translationY = offsetY
                        )
                )
                IconButton(
                    onClick = { zoomedPreviewUri = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(14.dp)
                        .background(PanelGlassStrong, CircleShape)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Cerrar zoom", tint = Color.White)
                }
                ProTelemetryPill(
                    label = "ZOOM",
                    value = String.format(Locale.US, "%.1f× • 2× TAP RESET", scale),
                    accentColor = AmberPro,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(24.dp)
                )
            }
        }
    }
}

private fun categoryIconFor(cat: GalleryCategory): ImageVector = when (cat) {
    GalleryCategory.ALL -> Icons.Default.PhotoLibrary
    GalleryCategory.VIDEOS -> Icons.Default.Videocam
    GalleryCategory.FAVORITES -> Icons.Default.Favorite
    GalleryCategory.EDITED -> Icons.Default.Edit
    GalleryCategory.RAW -> Icons.Default.RawOn
    GalleryCategory.AI_ENHANCED -> Icons.Default.AutoAwesome
    GalleryCategory.SCREENSHOTS -> Icons.Default.Screenshot
    GalleryCategory.ALBUMS -> Icons.Default.Folder
    GalleryCategory.TRASH -> Icons.Default.Delete
}
