package com.appswebnetkz.domofon

import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.MifareClassic
import android.nfc.tech.MifareUltralight
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.appswebnetkz.domofon.data.SavedTag
import com.appswebnetkz.domofon.data.TagRepository
import com.appswebnetkz.domofon.ui.theme.NfcTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity(), NfcAdapter.ReaderCallback {
    private lateinit var repository: TagRepository
    private val tags = mutableStateListOf<SavedTag>()
    private var selectedTagId by mutableStateOf<String?>(null)
    private var activeTagId by mutableStateOf<String?>(null)
    private var lastScannedUid by mutableStateOf<String?>(null)
    private var lastScannedType by mutableStateOf<String?>(null)
    private var statusText by mutableStateOf("Поднесите RFID/NFC метку к телефону.")
    private var nfcAvailable by mutableStateOf(true)
    private var isReaderModeEnabled by mutableStateOf(false)
    private var nfcAdapter: NfcAdapter? = null

    private var showSaveDialog by mutableStateOf(false)
    private var dialogTagName by mutableStateOf("")
    private var pendingScannedUid by mutableStateOf<String?>(null)
    private var pendingScannedType by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        repository = TagRepository(this)
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        nfcAvailable = nfcAdapter != null
        statusText = if (nfcAvailable) {
            "NFC доступен. Поднесите метку для считывания."
        } else {
            "На этом телефоне NFC недоступен."
        }
        reloadTags()

        setContent {
            NfcTheme {
                AppContent(
                    nfcAvailable = nfcAvailable,
                    statusText = statusText,
                    savedTags = tags,
                    selectedTagId = selectedTagId,
                    activeTagId = activeTagId,
                    lastScannedUid = lastScannedUid,
                    lastScannedType = lastScannedType,
                    isReaderModeEnabled = isReaderModeEnabled,
                    showSaveDialog = showSaveDialog,
                    pendingScannedUid = pendingScannedUid,
                    pendingScannedType = pendingScannedType,
                    dialogTagName = dialogTagName,
                    onTagSelected = { selectAndActivateTag(it) },
                    onUseSelectedTag = { useSelectedTag() },
                    onDeleteTag = { deleteTag(it) },
                    onDialogTagNameChange = { dialogTagName = it },
                    onDialogSave = { savePendingScannedTag() },
                    onDialogDismiss = { dismissSaveDialog() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enableReaderMode()
    }

    override fun onPause() {
        disableReaderMode()
        super.onPause()
    }

    override fun onTagDiscovered(tag: Tag?) {
        val discoveredTag = tag ?: return
        val tagUid = discoveredTag.id.toHexString()
        val keyType = detectKeyType(discoveredTag)

        runOnUiThread {
            if (showSaveDialog && pendingScannedUid == tagUid) {
                return@runOnUiThread
            }

            lastScannedUid = tagUid
            lastScannedType = keyType
            pendingScannedUid = tagUid
            pendingScannedType = keyType
            dialogTagName = ""
            showSaveDialog = true
            statusText = "Считан ключ $keyType, UID: $tagUid"
        }
    }

    private fun enableReaderMode() {
        val adapter = nfcAdapter ?: return
        val flags = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V or
            NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK

        adapter.enableReaderMode(this, this, flags, null)
        isReaderModeEnabled = true
    }

    private fun disableReaderMode() {
        val adapter = nfcAdapter ?: return
        adapter.disableReaderMode(this)
        isReaderModeEnabled = false
    }

    private fun reloadTags() {
        val loadedTags = repository.getTags()
        tags.clear()
        tags.addAll(loadedTags)

        activeTagId = repository.getActiveTagId()
        if (activeTagId != null && loadedTags.none { it.id == activeTagId }) {
            repository.setActiveTag(null)
            activeTagId = null
        }

        if (selectedTagId == null || loadedTags.none { it.id == selectedTagId }) {
            selectedTagId = activeTagId ?: loadedTags.firstOrNull()?.id
        }
    }

    private fun savePendingScannedTag() {
        val uid = pendingScannedUid
        if (uid == null) {
            statusText = "Сначала отсканируйте RFID/NFC метку."
            dismissSaveDialog()
            return
        }

        val name = dialogTagName.trim()
        if (name.isEmpty()) {
            statusText = "Введите название ключа."
            return
        }

        val keyType = pendingScannedType ?: KEY_TYPE_NFC_OTHER
        val savedTag = repository.saveOrUpdateTag(name = name, uidHex = uid, keyType = keyType)
        selectedTagId = savedTag.id
        reloadTags()
        dismissSaveDialog()
        statusText = "Ключ \"$name\" сохранен локально."
    }

    private fun dismissSaveDialog() {
        showSaveDialog = false
        dialogTagName = ""
        pendingScannedUid = null
        pendingScannedType = null
    }

    private fun activateSelectedTag() {
        val id = selectedTagId ?: return
        repository.setActiveTag(id)
        activeTagId = id
        statusText = "Активная метка обновлена."
    }

    private fun selectAndActivateTag(tagId: String) {
        selectedTagId = tagId
        activateSelectedTag()
    }

    private fun useSelectedTag() {
        val id = selectedTagId
        if (id == null) {
            statusText = "Выберите метку."
            return
        }

        repository.setActiveTag(id)
        activeTagId = id
        statusText = "Метка выбрана."
        Toast.makeText(this, "Активная метка установлена", Toast.LENGTH_SHORT).show()
    }

    private fun deleteTag(tagId: String) {
        repository.removeTag(tagId)
        if (selectedTagId == tagId) {
            selectedTagId = null
        }
        reloadTags()
        statusText = "Метка удалена."
    }

    private fun detectKeyType(tag: Tag): String {
        val techList = tag.techList.toSet()
        return when {
            techList.contains(MifareClassic::class.java.name) -> KEY_TYPE_MIFARE_CLASSIC
            techList.contains(MifareUltralight::class.java.name) -> KEY_TYPE_MIFARE_ULTRALIGHT
            else -> KEY_TYPE_NFC_OTHER
        }
    }

    private companion object {
        private const val KEY_TYPE_MIFARE_CLASSIC = "Mifare Classic UID"
        private const val KEY_TYPE_MIFARE_ULTRALIGHT = "Mifare Ultralight UID"
        private const val KEY_TYPE_NFC_OTHER = "NFC UID (другой тип)"
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun AppContent(
    nfcAvailable: Boolean,
    statusText: String,
    savedTags: List<SavedTag>,
    selectedTagId: String?,
    activeTagId: String?,
    lastScannedUid: String?,
    lastScannedType: String?,
    isReaderModeEnabled: Boolean,
    showSaveDialog: Boolean,
    pendingScannedUid: String?,
    pendingScannedType: String?,
    dialogTagName: String,
    onTagSelected: (String) -> Unit,
    onUseSelectedTag: () -> Unit,
    onDeleteTag: (String) -> Unit,
    onDialogTagNameChange: (String) -> Unit,
    onDialogSave: () -> Unit,
    onDialogDismiss: () -> Unit
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(text = stringResource(id = R.string.main_screen_title)) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!nfcAvailable) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "NFC недоступен. Приложение не сможет читать метки.",
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = statusText,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Text(
                text = if (isReaderModeEnabled) "Считыватель NFC включен." else "Считыватель NFC выключен.",
                style = MaterialTheme.typography.bodySmall
            )

            if (lastScannedUid != null) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Последняя метка: $lastScannedUid",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Тип: ${lastScannedType ?: "не определен"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            HomeScreen(
                savedTags = savedTags,
                selectedTagId = selectedTagId,
                activeTagId = activeTagId,
                onTagSelected = onTagSelected,
                onUseSelectedTag = onUseSelectedTag,
                onDeleteTag = onDeleteTag
            )
        }
    }

    if (showSaveDialog) {
        SaveTagDialog(
            uid = pendingScannedUid,
            keyType = pendingScannedType,
            tagName = dialogTagName,
            onTagNameChange = onDialogTagNameChange,
            onSave = onDialogSave,
            onDismiss = onDialogDismiss
        )
    }
}

@Composable
private fun HomeScreen(
    savedTags: List<SavedTag>,
    selectedTagId: String?,
    activeTagId: String?,
    onTagSelected: (String) -> Unit,
    onUseSelectedTag: () -> Unit,
    onDeleteTag: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Сохраненные метки",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )

        if (savedTags.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Список пуст. Поднесите метку, затем сохраните ее в модальном окне.",
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items = savedTags, key = { it.id }) { tag ->
                    val isActive = tag.id == activeTagId
                    val isSelected = tag.id == selectedTagId

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onTagSelected(tag.id) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (isActive) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { onTagSelected(tag.id) }
                            )

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = tag.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "UID: ${tag.uidHex}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "Тип: ${tag.keyType}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "Сохранена: ${formatTimestamp(tag.scannedAt)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (isActive) {
                                    Text(
                                        text = "Активная",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            IconButton(onClick = { onDeleteTag(tag.id) }) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Удалить ключ",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onUseSelectedTag,
                enabled = selectedTagId != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Исползовать")
            }
        }
    }
}

@Composable
private fun SaveTagDialog(
    uid: String?,
    keyType: String?,
    tagName: String,
    onTagNameChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Название")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (uid != null) {
                    Text(
                        text = "UID: $uid",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (keyType != null) {
                    Text(
                        text = "Тип: $keyType",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                OutlinedTextField(
                    value = tagName,
                    onValueChange = onTagNameChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Название") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onSave,
                enabled = tagName.trim().isNotEmpty()
            ) {
                Text("Сохранить")
            }
        }
    )
}

private fun ByteArray.toHexString(): String =
    joinToString(separator = "") { byte ->
        "%02X".format(Locale.US, byte.toInt() and 0xFF)
    }

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

private fun formatTimestamp(timestamp: Long): String =
    Instant.ofEpochMilli(timestamp)
        .atZone(ZoneId.systemDefault())
        .format(dateFormatter)
