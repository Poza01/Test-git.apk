package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.download.DownloadHelper
import com.example.data.download.DownloadItem
import com.example.data.download.FileCategory
import kotlinx.coroutines.launch
import java.util.Locale

enum class DownloadSortOption(val label: String) {
    NEWEST("ล่าสุด"),
    OLDEST("เก่าสุด"),
    SIZE_DESC("ใหญ่สุด"),
    SIZE_ASC("เล็กสุด"),
    NAME_ASC("ชื่อ A-Z")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsSheet(
    onDismiss: () -> Unit,
    onOpenInNovelReader: ((text: String, title: String) -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val downloads by DownloadHelper.downloadsFlow.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(FileCategory.ALL) }
    var currentSort by remember { mutableStateOf(DownloadSortOption.NEWEST) }
    var showSortMenu by remember { mutableStateOf(false) }

    // Multi-selection states
    var isSelectionMode by remember { mutableStateOf(false) }
    val selectedItemPaths = remember { mutableStateListOf<String>() }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    // Dialog states
    var fileToDelete by remember { mutableStateOf<DownloadItem?>(null) }
    var fileToRename by remember { mutableStateOf<DownloadItem?>(null) }
    var renameInputText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        DownloadHelper.refreshDownloads(context)
    }

    LaunchedEffect(downloads) {
        val validPaths = downloads.map { it.file.absolutePath }.toSet()
        selectedItemPaths.removeAll { it !in validPaths }
        if (downloads.isEmpty()) {
            isSelectionMode = false
        }
    }

    // Filter & Sort list
    val filteredList = remember(downloads, searchQuery, selectedCategory, currentSort) {
        downloads.filter { item ->
            val matchesSearch = searchQuery.isBlank() || item.fileName.contains(searchQuery, ignoreCase = true)
            val matchesCategory = selectedCategory == FileCategory.ALL || item.category == selectedCategory
            matchesSearch && matchesCategory
        }.let { list ->
            when (currentSort) {
                DownloadSortOption.NEWEST -> list.sortedByDescending { it.lastModified }
                DownloadSortOption.OLDEST -> list.sortedBy { it.lastModified }
                DownloadSortOption.SIZE_DESC -> list.sortedByDescending { it.fileSize }
                DownloadSortOption.SIZE_ASC -> list.sortedBy { it.fileSize }
                DownloadSortOption.NAME_ASC -> list.sortedBy { it.fileName.lowercase(Locale.getDefault()) }
            }
        }
    }

    val totalSizeFormatted = remember(downloads) {
        val totalBytes = downloads.sumOf { it.fileSize }
        when {
            totalBytes < 1024 -> "$totalBytes B"
            totalBytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", totalBytes / 1024.0)
            totalBytes < 1024 * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", totalBytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", totalBytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(bottom = 8.dp)
        ) {
            // Drag handle pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .width(32.dp)
                        .height(3.5.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                ) {}
            }

            // Minimalist Header Bar
            if (isSelectionMode) {
                // Selection Mode Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                isSelectionMode = false
                                selectedItemPaths.clear()
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "ยกเลิกการเลือก",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "เลือกแล้ว ${selectedItemPaths.size} รายการ",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Select All / Deselect All
                        val allSelected = filteredList.isNotEmpty() && filteredList.all { selectedItemPaths.contains(it.file.absolutePath) }
                        TextButton(
                            onClick = {
                                if (allSelected) {
                                    selectedItemPaths.clear()
                                } else {
                                    selectedItemPaths.clear()
                                    selectedItemPaths.addAll(filteredList.map { it.file.absolutePath })
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (allSelected) "ยกเลิกเลือก" else "เลือกทั้งหมด",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        // Batch Delete Button
                        IconButton(
                            onClick = {
                                if (selectedItemPaths.isNotEmpty()) {
                                    showBatchDeleteConfirm = true
                                }
                            },
                            enabled = selectedItemPaths.isNotEmpty(),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "ลบที่เลือก",
                                tint = if (selectedItemPaths.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            } else {
                // Normal Minimalist Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DownloadDone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "ดาวน์โหลด",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${downloads.size} ไฟล์ • $totalSizeFormatted",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (downloads.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    isSelectionMode = true
                                    selectedItemPaths.clear()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Checklist,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "เลือกลบ",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                coroutineScope.launch {
                                    sheetState.hide()
                                    onDismiss()
                                }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "ปิด",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            // Minimal Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                placeholder = { Text("ค้นหาไฟล์...", fontSize = 13.sp) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "ค้นหา",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "ล้าง", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f),
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                    unfocusedBorderColor = Color.Transparent
                )
            )

            // Category Filter Chips & Sort Button Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Compact Sort Chip
                Box {
                    AssistChip(
                        onClick = { showSortMenu = true },
                        label = {
                            Text(
                                text = currentSort.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Sort,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                            labelColor = MaterialTheme.colorScheme.onSurface
                        ),
                        border = null
                    )

                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        DownloadSortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        fontSize = 13.sp,
                                        fontWeight = if (option == currentSort) FontWeight.Bold else FontWeight.Normal,
                                        color = if (option == currentSort) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    currentSort = option
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }

                FileCategory.entries.forEach { category ->
                    val count = remember(downloads, category) {
                        if (category == FileCategory.ALL) downloads.size
                        else downloads.count { it.category == category }
                    }

                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        label = {
                            Text(
                                text = if (category == FileCategory.ALL) "ทั้งหมด ($count)" else "${category.label} ($count)",
                                fontSize = 11.sp,
                                fontWeight = if (selectedCategory == category) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = null
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // File List or Empty State
            if (filteredList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (searchQuery.isNotEmpty()) Icons.Default.Search else Icons.Default.DownloadDone,
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (searchQuery.isNotEmpty()) "ไม่พบไฟล์ที่ตรงกับคำค้นหา" else "ยังไม่มีไฟล์ดาวน์โหลด",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium, fontSize = 14.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (searchQuery.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { searchQuery = "" },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("ล้างคำค้นหา", fontSize = 12.sp)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredList, key = { it.file.absolutePath }) { item ->
                        val isSelected = selectedItemPaths.contains(item.file.absolutePath)
                        MinimalDownloadItemCard(
                            item = item,
                            isSelectionMode = isSelectionMode,
                            isSelected = isSelected,
                            onToggleSelection = {
                                if (isSelected) {
                                    selectedItemPaths.remove(item.file.absolutePath)
                                } else {
                                    selectedItemPaths.add(item.file.absolutePath)
                                }
                            },
                            onClick = {
                                if (isSelectionMode) {
                                    if (isSelected) {
                                        selectedItemPaths.remove(item.file.absolutePath)
                                    } else {
                                        selectedItemPaths.add(item.file.absolutePath)
                                    }
                                } else {
                                    DownloadHelper.openFile(context, item)
                                }
                            },
                            onRename = {
                                fileToRename = item
                                renameInputText = item.fileName.substringBeforeLast(".")
                            },
                            onOpenInTts = if (item.isNovelOrText && onOpenInNovelReader != null) {
                                {
                                    coroutineScope.launch {
                                        val text = DownloadHelper.readFileContent(item.file)
                                        if (text.isNotBlank()) {
                                            sheetState.hide()
                                            onDismiss()
                                            onOpenInNovelReader(text, item.fileName.substringBeforeLast("."))
                                        }
                                    }
                                }
                            } else null,
                            onShare = { DownloadHelper.shareFile(context, item) },
                            onDelete = { fileToDelete = item }
                        )
                    }
                }
            }
        }
    }

    // Rename File Dialog
    if (fileToRename != null) {
        val target = fileToRename!!
        val originalExt = remember(target) { target.file.extension }
        AlertDialog(
            onDismissRequest = { fileToRename = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            },
            title = {
                Text(
                    text = "เปลี่ยนชื่อไฟล์",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp)
                )
            },
            text = {
                Column {
                    Text(
                        text = "ใส่นามสกุลเดิมให้อัตโนมัติ: .$originalExt",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = renameInputText,
                        onValueChange = { renameInputText = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        trailingIcon = {
                            if (originalExt.isNotBlank()) {
                                Text(
                                    text = ".$originalExt",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 12.dp)
                                )
                            }
                        }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = renameInputText.trim()
                        if (trimmed.isBlank()) {
                            Toast.makeText(context, "ชื่อไฟล์ต้องไม่ว่างเปล่า", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        if (trimmed.contains("/") || trimmed.contains("\\") || trimmed.contains("..")) {
                            Toast.makeText(context, "ชื่อไฟล์มีอักขระที่ไม่อนุญาต (/, \\, ..)", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val sanitizedBase = DownloadHelper.sanitizeFileName(trimmed)
                        val finalName = if (originalExt.isNotBlank()) "$sanitizedBase.$originalExt" else sanitizedBase
                        coroutineScope.launch {
                            val success = DownloadHelper.renameFile(context, target, finalName)
                            if (success) {
                                Toast.makeText(context, "เปลี่ยนชื่อเรียบร้อย", Toast.LENGTH_SHORT).show()
                                fileToRename = null
                            } else {
                                Toast.makeText(context, "ไม่สามารถเปลี่ยนชื่อได้ (อาจมีชื่อนี้อยู่แล้ว)", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("บันทึก", fontSize = 13.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { fileToRename = null }) {
                    Text("ยกเลิก", fontSize = 13.sp)
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Single Delete Confirmation Dialog
    if (fileToDelete != null) {
        val target = fileToDelete!!
        AlertDialog(
            onDismissRequest = { fileToDelete = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
            },
            title = {
                Text(
                    text = "ลบไฟล์ดาวน์โหลด?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp)
                )
            },
            text = {
                Text(
                    text = "คุณต้องการลบไฟล์ \"${target.fileName}\" ใช่หรือไม่? (ไฟล์จะถูกลบออกจากเครื่องอย่างถาวร)",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            DownloadHelper.deleteFile(context, target)
                            selectedItemPaths.remove(target.file.absolutePath)
                            fileToDelete = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("ลบถาวร", color = MaterialTheme.colorScheme.onError, fontSize = 13.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { fileToDelete = null }) {
                    Text("ยกเลิก", fontSize = 13.sp)
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Batch Delete Confirmation Dialog
    if (showBatchDeleteConfirm) {
        val selectedSnapshot = selectedItemPaths.toList()
        val itemsToDelete = remember(selectedSnapshot, downloads) {
            downloads.filter { selectedSnapshot.contains(it.file.absolutePath) }
        }
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(26.dp)
                )
            },
            title = {
                Text(
                    text = "ลบ ${itemsToDelete.size} ไฟล์ที่เลือก?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp)
                )
            },
            text = {
                Text(
                    text = "ไฟล์ทั้งหมดที่เลือกจะถูกลบออกจากเครื่องอย่างถาวร ไม่สามารถกู้คืนได้",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            val deletedCount = DownloadHelper.deleteMultipleFiles(context, itemsToDelete)
                            Toast.makeText(context, "ลบแล้ว $deletedCount ไฟล์", Toast.LENGTH_SHORT).show()
                            selectedItemPaths.clear()
                            isSelectionMode = false
                            showBatchDeleteConfirm = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("ลบ (${itemsToDelete.size})", color = MaterialTheme.colorScheme.onError, fontSize = 13.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) {
                    Text("ยกเลิก", fontSize = 13.sp)
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }
}

@Composable
fun MinimalDownloadItemCard(
    item: DownloadItem,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelection: () -> Unit,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onOpenInTts: (() -> Unit)? = null,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val (icon, iconTint, bgTint) = getFileVisuals(item.category)

    val extensionLabel = remember(item.file) {
        val ext = item.file.extension.uppercase()
        if (ext.isNotBlank()) ext else "FILE"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        ),
        border = if (isSelected) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Checkbox in selection mode
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelection() },
                    modifier = Modifier.size(36.dp),
                    colors = CheckboxDefaults.colors(
                        checkedColor = MaterialTheme.colorScheme.primary
                    )
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            // File Icon
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            // File Information
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium, fontSize = 13.5.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = bgTint.copy(alpha = 0.85f)
                    ) {
                        Text(
                            text = extensionLabel,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = iconTint,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }

                    Text(
                        text = item.formattedSize,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Normal),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = item.formattedDate,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Quick Read TTS button if available and not in selection mode
            if (!isSelectionMode && onOpenInTts != null) {
                IconButton(
                    onClick = onOpenInTts,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.RecordVoiceOver,
                        contentDescription = "อ่านด้วยเสียง TTS",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 3-dots Menu if not in selection mode
            if (!isSelectionMode) {
                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "เมนูเพิ่มเติม",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        DropdownMenuItem(
                            text = { Text("เปิดไฟล์", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showMenu = false
                                onClick()
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("เปลี่ยนชื่อไฟล์", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showMenu = false
                                onRename()
                            }
                        )

                        if (onOpenInTts != null) {
                            DropdownMenuItem(
                                text = { Text("อ่านด้วยเสียง (TTS)", fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.RecordVoiceOver,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenInTts()
                                }
                            )
                        }

                        DropdownMenuItem(
                            text = { Text("แชร์ไฟล์", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showMenu = false
                                onShare()
                            }
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        DropdownMenuItem(
                            text = { Text("ลบไฟล์", color = MaterialTheme.colorScheme.error, fontSize = 13.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showMenu = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun getFileVisuals(category: FileCategory): Triple<ImageVector, Color, Color> {
    return when (category) {
        FileCategory.NOVEL -> Triple(
            Icons.Default.Description,
            Color(0xFF0288D1),
            Color(0xFF0288D1).copy(alpha = 0.15f)
        )
        FileCategory.DOCUMENT -> Triple(
            Icons.Default.PictureAsPdf,
            Color(0xFFE53935),
            Color(0xFFE53935).copy(alpha = 0.15f)
        )
        FileCategory.AUDIO -> Triple(
            Icons.Default.Audiotrack,
            Color(0xFF8E24AA),
            Color(0xFF8E24AA).copy(alpha = 0.15f)
        )
        FileCategory.IMAGE -> Triple(
            Icons.Default.Image,
            Color(0xFFFB8C00),
            Color(0xFFFB8C00).copy(alpha = 0.15f)
        )
        FileCategory.ARCHIVE -> Triple(
            Icons.Default.FolderZip,
            Color(0xFF43A047),
            Color(0xFF43A047).copy(alpha = 0.15f)
        )
        else -> Triple(
            Icons.Default.InsertDriveFile,
            Color(0xFF78909C),
            Color(0xFF78909C).copy(alpha = 0.15f)
        )
    }
}
