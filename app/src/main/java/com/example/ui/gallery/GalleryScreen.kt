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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.rememberAsyncImagePainter
import com.example.core.StorageManager
import com.example.domain.model.GalleryCategory
import com.example.domain.model.GallerySortOrder
import com.example.domain.model.MediaItemRecord
import com.example.gallery.GalleryAndSettingsViewModel
import com.example.ui.theme.AmberPro
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.PanelGlass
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
    val media by viewModel.filteredMedia.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()

    var showSortMenu by remember { mutableStateOf(false) }
    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf("") }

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
        // Header + Search
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Galería Inteligente", style = MaterialTheme.typography.titleMedium)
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

        OutlinedTextField(
            value = filterState.searchQuery,
            onValueChange = viewModel::setSearchQuery,
            placeholder = { Text("Buscar por nombre, modo o álbum...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )

        // Category Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GalleryCategory.entries.forEach { cat ->
                FilterChip(
                    selected = filterState.category == cat,
                    onClick = { viewModel.setCategory(cat) },
                    label = { Text(cat.label, fontSize = 11.sp) }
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
                FilterChip(
                    selected = filterState.selectedAlbumFilter == null,
                    onClick = { viewModel.setAlbumFilter(null) },
                    label = { Text("Todos los álbumes", fontSize = 11.sp) }
                )
                albums.forEach { album ->
                    FilterChip(
                        selected = filterState.selectedAlbumFilter == album.name,
                        onClick = { viewModel.setAlbumFilter(album.name) },
                        label = { Text(album.name, fontSize = 11.sp) }
                    )
                }
            }
        }

        // Batch Multi-Select Bar
        if (filterState.selectedIds.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ElectricViolet.copy(alpha = 0.2f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${filterState.selectedIds.size} seleccionados", style = MaterialTheme.typography.labelMedium)
                Row {
                    IconButton(onClick = { viewModel.moveSelectedToTrash() }) {
                        Icon(Icons.Default.Delete, contentDescription = "Mover a papelera", tint = CrimsonAlert)
                    }
                    TextButton(onClick = { viewModel.clearSelection() }) { Text("Cancelar") }
                }
            }
        }

        if (media.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(56.dp))
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("No hay elementos en ${filterState.category.label}", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Captura fotos/vídeos o importa desde tu dispositivo usando el selector.", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(onClick = { multiImportPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }) {
                        Text("Importar del Dispositivo")
                    }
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
                                width = if (isSelected) 2.5.dp else 0.5.dp,
                                color = if (isSelected) SapphireBlue else Color.White.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .combinedClickable(
                                onClick = {
                                    if (filterState.selectedIds.isNotEmpty()) {
                                        viewModel.toggleSelection(item.id)
                                    } else {
                                        viewModel.inspectItem(item)
                                    }
                                },
                                onLongClick = { viewModel.toggleSelection(item.id) }
                            )
                    ) {
                        Image(
                            painter = rememberAsyncImagePainter(Uri.parse(item.uriString)),
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (item.isVideo) {
                                Icon(Icons.Default.Videocam, contentDescription = "Vídeo", tint = Color.White, modifier = Modifier.size(16.dp).background(PanelGlass, RoundedCornerShape(4.dp)).padding(2.dp))
                            }
                            if (item.isAiEnhanced) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = "IA", tint = SapphireBlue, modifier = Modifier.size(16.dp).background(PanelGlass, RoundedCornerShape(4.dp)).padding(2.dp))
                            }
                            if (item.isRaw) {
                                Text("RAW", fontSize = 8.sp, color = AmberPro, modifier = Modifier.background(PanelGlass, RoundedCornerShape(4.dp)).padding(horizontal = 3.dp, vertical = 1.dp))
                            }
                        }
                        if (item.isFavorite) {
                            Icon(
                                Icons.Default.Favorite,
                                contentDescription = "Favorito",
                                tint = CrimsonAlert,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).size(16.dp)
                            )
                        }
                        if (isSelected) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "Seleccionado",
                                tint = SapphireBlue,
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Detail & EXIF Dialog
    filterState.inspectedItem?.let { item ->
        val exif = filterState.inspectedExif
        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(item.createdAtMillis))
        AlertDialog(
            onDismissRequest = { viewModel.inspectItem(null) },
            title = { Text(item.displayName, maxLines = 1) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Image(
                        painter = rememberAsyncImagePainter(Uri.parse(item.uriString)),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(10.dp))
                    )
                    Text("Fecha: $dateStr • Modo: ${item.captureMode}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Resolución: ${item.width}×${item.height} • Tamaño: ${(item.sizeBytes / 1024).coerceAtLeast(1)} KB",
                        style = MaterialTheme.typography.labelSmall
                    )
                    if (exif != null && (exif.iso != null || exif.shutterSpeed != null || exif.aperture != null)) {
                        Text(
                            "EXIF: ${listOfNotNull(exif.iso, exif.shutterSpeed, exif.aperture, exif.focalLength).joinToString(" • ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SapphireBlue
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                viewModel.toggleSelection(item.id)
                                viewModel.moveSelectedToTrash()
                                viewModel.inspectItem(null)
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Papelera", tint = CrimsonAlert)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (!item.isVideo) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            viewModel.inspectItem(null)
                            onOpenInAiStudio(Uri.parse(item.uriString))
                        }) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("AI Studio")
                        }
                        Button(onClick = {
                            viewModel.inspectItem(null)
                            onOpenInEditor(Uri.parse(item.uriString), item.originalUriString?.let(Uri::parse))
                        }) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Editar")
                        }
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
}
