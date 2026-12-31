package com.chandyou.downloadman.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chandyou.downloadman.R
import com.chandyou.downloadman.core.browser.AdblockListSyncer
import com.chandyou.downloadman.core.model.AdblockRule
import com.chandyou.downloadman.core.model.AdblockSource
import com.chandyou.downloadman.core.model.BrowserScript
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AdblockRulesDialog(
    rules: List<AdblockRule>,
    onAddRule: (String, String, String) -> Unit,
    onImportFilterList: (String) -> Unit,
    onToggleRule: (AdblockRule) -> Unit,
    onDeleteRule: (AdblockRule) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var ruleType by remember { mutableStateOf(AdblockRule.TYPE_CSS) }
    var hostInput by remember { mutableStateOf("") }
    var patternInput by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val content = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            val buf = java.io.ByteArrayOutputStream()
                            val chunk = ByteArray(16 * 1024)
                            var total = 0
                            while (total < 15 * 1024 * 1024) {
                                val n = input.read(chunk)
                                if (n <= 0) break
                                buf.write(chunk, 0, n)
                                total += n
                            }
                            buf.toString(Charsets.UTF_8.name())
                        }
                    }.getOrNull().orEmpty()
                }
                if (content.isNotBlank()) {
                    onImportFilterList(content)
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.adblock_manage_rules)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = ruleType == AdblockRule.TYPE_CSS,
                        onClick = { ruleType = AdblockRule.TYPE_CSS },
                        label = { Text(stringResource(R.string.adblock_rule_css)) }
                    )
                    FilterChip(
                        selected = ruleType == AdblockRule.TYPE_DOMAIN,
                        onClick = { ruleType = AdblockRule.TYPE_DOMAIN },
                        label = { Text(stringResource(R.string.adblock_rule_domain)) }
                    )
                }
                OutlinedTextField(
                    value = hostInput,
                    onValueChange = { hostInput = it },
                    label = { Text(stringResource(R.string.adblock_host_label)) },
                    placeholder = { Text("*") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = patternInput,
                    onValueChange = { patternInput = it },
                    label = {
                        Text(
                            stringResource(
                                if (ruleType == AdblockRule.TYPE_CSS) R.string.adblock_selector_label
                                else R.string.adblock_domain_label
                            )
                        )
                    },
                    placeholder = { Text(if (ruleType == AdblockRule.TYPE_CSS) ".ad-banner" else "ads.example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(
                        enabled = patternInput.isNotBlank(),
                        onClick = {
                            onAddRule(hostInput.trim().ifBlank { AdblockRule.HOST_ALL }, ruleType, patternInput.trim())
                            patternInput = ""
                        }
                    ) {
                        Text(stringResource(R.string.adblock_add_rule))
                    }
                    TextButton(onClick = { importPicker.launch(arrayOf("text/plain", "text/*")) }) {
                        Text(stringResource(R.string.adblock_import_list))
                    }
                    if (rules.isNotEmpty()) {
                        TextButton(onClick = onClearAll) {
                            Text(stringResource(R.string.clear_all))
                        }
                    }
                }
                HorizontalDivider()
                if (rules.isEmpty()) {
                    Text(
                        text = stringResource(R.string.adblock_empty_rules),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .size(width = 360.dp, height = 220.dp)
                    ) {
                        items(rules, key = { it.id }, contentType = { "adblock_rule" }) { rule ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Switch(
                                    checked = rule.enabled,
                                    onCheckedChange = { onToggleRule(rule) }
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = rule.pattern,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${rule.host} (${rule.ruleType})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onDeleteRule(rule) }) {
                                    Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.delete))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun AdblockSourcesDialog(
    sources: List<AdblockSource>,
    onAddAndSync: (String, String) -> Unit,
    onSyncSource: suspend (AdblockSource) -> Unit,
    onSyncAll: suspend () -> Unit,
    onToggleSource: (AdblockSource) -> Unit,
    onDeleteSource: (AdblockSource) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var nameInput by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    var isSyncing by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.adblock_sources)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.adblock_presets_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AdblockListSyncer.DEFAULT_PRESETS.forEach { preset ->
                        val alreadyAdded = sources.any { it.url.equals(preset.url, ignoreCase = true) }
                        FilterChip(
                            selected = alreadyAdded,
                            enabled = !isSyncing && !alreadyAdded,
                            onClick = { onAddAndSync(preset.name, preset.url) },
                            label = { Text(preset.name, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text(stringResource(R.string.name_label)) },
                    placeholder = { Text("EasyList / GitHub hosts") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text(stringResource(R.string.adblock_source_url_label)) },
                    placeholder = { Text("https://raw.githubusercontent.com/.../hosts.txt") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(
                        enabled = urlInput.isNotBlank() && !isSyncing,
                        onClick = {
                            val cleanUrl = urlInput.trim()
                            val cleanName = nameInput.trim().ifEmpty { cleanUrl.substringAfterLast('/').ifEmpty { cleanUrl } }
                            onAddAndSync(cleanName, cleanUrl)
                            nameInput = ""
                            urlInput = ""
                        }
                    ) {
                        Text(stringResource(R.string.adblock_source_add))
                    }
                    if (sources.isNotEmpty()) {
                        TextButton(
                            enabled = !isSyncing,
                            onClick = {
                                scope.launch {
                                    isSyncing = true
                                    onSyncAll()
                                    isSyncing = false
                                }
                            }
                        ) {
                            Text(stringResource(R.string.adblock_sync_all))
                        }
                    }
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    }
                }
                HorizontalDivider()
                if (sources.isEmpty()) {
                    Text(
                        text = stringResource(R.string.adblock_sources_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .size(width = 360.dp, height = 220.dp)
                    ) {
                        items(sources, key = { it.id }, contentType = { "adblock_source" }) { source ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Switch(
                                    checked = source.enabled,
                                    onCheckedChange = { onToggleSource(source) }
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = source.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${source.url} • ${stringResource(R.string.adblock_source_rules_count, source.ruleCount)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    enabled = !isSyncing,
                                    onClick = {
                                        scope.launch {
                                            isSyncing = true
                                            onSyncSource(source)
                                            isSyncing = false
                                        }
                                    }
                                ) {
                                    Icon(painterResource(R.drawable.ic_retry), contentDescription = stringResource(R.string.reload))
                                }
                                IconButton(onClick = { onDeleteSource(source) }) {
                                    Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.delete))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
internal fun BrowserScriptsDialog(
    scripts: List<BrowserScript>,
    onSaveScript: (BrowserScript) -> Unit,
    onToggleScript: (BrowserScript) -> Unit,
    onDeleteScript: (BrowserScript) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var editingId by remember { mutableStateOf(0L) }
    var nameInput by remember { mutableStateOf("") }
    var hostInput by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()
    val jsPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val content = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            val buf = java.io.ByteArrayOutputStream()
                            val chunk = ByteArray(8 * 1024)
                            var total = 0
                            while (total < 512 * 1024) {
                                val n = input.read(chunk)
                                if (n <= 0) break
                                buf.write(chunk, 0, n)
                                total += n
                            }
                            buf.toString(Charsets.UTF_8.name())
                        }
                    }.getOrNull().orEmpty()
                }
                if (content.isNotBlank()) {
                    codeInput = content
                    if (nameInput.isBlank()) {
                        nameInput = uri.lastPathSegment?.substringAfterLast('/')?.removeSuffix(".js").orEmpty()
                    }
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.browser_scripts)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text(stringResource(R.string.name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = hostInput,
                    onValueChange = { hostInput = it },
                    label = { Text(stringResource(R.string.browser_script_host_label)) },
                    placeholder = { Text("*") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it },
                    label = { Text(stringResource(R.string.browser_script_code_label)) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(
                        enabled = codeInput.isNotBlank(),
                        onClick = {
                            val cleanName = nameInput.trim().ifEmpty { "Script" }
                            val cleanHost = hostInput.trim().ifEmpty { AdblockRule.HOST_ALL }
                            onSaveScript(
                                BrowserScript(
                                    id = editingId,
                                    name = cleanName,
                                    hostPattern = cleanHost,
                                    code = codeInput.trim()
                                )
                            )
                            editingId = 0L
                            nameInput = ""
                            hostInput = ""
                            codeInput = ""
                        }
                    ) {
                        Text(stringResource(if (editingId != 0L) R.string.save else R.string.browser_script_add))
                    }
                    TextButton(onClick = { jsPicker.launch(arrayOf("application/javascript", "text/*")) }) {
                        Text(stringResource(R.string.browser_script_import))
                    }
                }
                HorizontalDivider()
                if (scripts.isEmpty()) {
                    Text(
                        text = stringResource(R.string.browser_scripts_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .size(width = 360.dp, height = 180.dp)
                    ) {
                        items(scripts, key = { it.id }, contentType = { "browser_script" }) { script ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Switch(
                                    checked = script.enabled,
                                    onCheckedChange = { onToggleScript(script) }
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = script.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = script.hostPattern,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = {
                                    editingId = script.id
                                    nameInput = script.name
                                    hostInput = script.hostPattern
                                    codeInput = script.code
                                }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.edit))
                                }
                                IconButton(onClick = {
                                    if (editingId == script.id) editingId = 0L
                                    onDeleteScript(script)
                                }) {
                                    Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.delete))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

