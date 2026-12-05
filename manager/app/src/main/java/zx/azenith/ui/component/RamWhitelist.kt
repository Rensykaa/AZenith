package zx.azenith.ui.component

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import zx.azenith.R

/**
 * Editor for the RAM Manager whitelist: packages ramd never closes.
 * The list lives in /data/local/tmp/vixun/ram_whitelist, one package per line,
 * which is the file ram_daemon.sh reads (WL=$D/ram_whitelist).
 */
private const val WL_DIR = "/data/local/tmp/vixun"
private const val WL_PATH = "$WL_DIR/ram_whitelist"
private val PKG_RE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

private data class WlApp(val label: String, val pkg: String, val icon: ImageBitmap?)

private fun readWhitelist(): List<String> =
    Shell.cmd("cat $WL_PATH 2>/dev/null").exec().out
        .map { it.trim() }
        .filter { PKG_RE.matches(it) }
        .distinct()

private fun writeWhitelist(list: List<String>) {
    // Only validated package names reach the shell line, so nothing needs quoting.
    val clean = list.filter { PKG_RE.matches(it) }.distinct()
    val body = if (clean.isEmpty()) ": > $WL_PATH" else "printf '%s\\n' ${clean.joinToString(" ")} > $WL_PATH"
    Shell.cmd("mkdir -p $WL_DIR", body, "chmod 666 $WL_PATH").exec()
}

private fun loadLaunchable(context: Context): List<WlApp> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .distinctBy { it.activityInfo.packageName }
        .map { ri ->
            val icon = runCatching { ri.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull()
            WlApp(ri.loadLabel(pm).toString(), ri.activityInfo.packageName, icon)
        }
        .sortedBy { it.label.lowercase() }
}

@Composable
private fun AppIconBox(icon: ImageBitmap?) {
    val shape = RoundedCornerShape(10.dp)
    if (icon != null) {
        Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(40.dp).clip(shape))
    } else {
        Box(modifier = Modifier.size(40.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant))
    }
}

@Composable
private fun AppLine(label: String?, pkg: String, icon: ImageBitmap?, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        AppIconBox(icon)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label ?: pkg,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (label != null) {
                Text(
                    text = pkg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun RamWhitelistDialog(visible: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var wl by remember { mutableStateOf<List<String>>(emptyList()) }
    var picking by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<WlApp>>(emptyList()) }

    LaunchedEffect(visible) {
        if (visible) {
            picking = false
            query = ""
            manual = ""
            wl = withContext(Dispatchers.IO) { readWhitelist() }
            if (apps.isEmpty()) {
                apps = withContext(Dispatchers.IO) { loadLaunchable(context) }
            }
        }
    }
    val byPkg = remember(apps) { apps.associateBy { it.pkg } }

    CustomContentDialog(
        visible = visible,
        title = stringResource(R.string.ram_whitelist),
        onDismiss = onDismiss,
        onConfirm = {
            val snapshot = wl
            scope.launch(Dispatchers.IO) { writeWhitelist(snapshot) }
            onDismiss()
        },
        confirmText = stringResource(R.string.ram_whitelist_save)
    ) {
        Column {
            Text(
                text = stringResource(R.string.ram_whitelist_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (picking) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.ram_whitelist_search)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                val shown = apps.filter { a ->
                    a.pkg !in wl && (query.isBlank() ||
                        a.label.contains(query, ignoreCase = true) ||
                        a.pkg.contains(query, ignoreCase = true))
                }
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                    items(shown, key = { it.pkg }) { a ->
                        AppLine(
                            label = a.label,
                            pkg = a.pkg,
                            icon = a.icon,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    wl = wl + a.pkg
                                    picking = false
                                    query = ""
                                }
                                .padding(vertical = 6.dp)
                        )
                    }
                }
                TextButton(onClick = { picking = false; query = "" }) {
                    Text(text = stringResource(R.string.ram_whitelist_back))
                }
            } else {
                if (wl.isEmpty()) {
                    Text(
                        text = stringResource(R.string.ram_whitelist_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        wl.forEach { p ->
                            val app = byPkg[p]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppLine(
                                    label = app?.label,
                                    pkg = p,
                                    icon = app?.icon,
                                    modifier = Modifier.weight(1f).padding(vertical = 4.dp)
                                )
                                IconButton(onClick = { wl = wl - p }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = manual,
                        onValueChange = { manual = it.trim() },
                        singleLine = true,
                        label = { Text(stringResource(R.string.ram_whitelist_hint)) },
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            if (PKG_RE.matches(manual) && manual !in wl) {
                                wl = wl + manual
                                manual = ""
                            }
                        },
                        enabled = PKG_RE.matches(manual)
                    ) {
                        Text(text = stringResource(R.string.ram_whitelist_add))
                    }
                }
                TextButton(onClick = { picking = true }) {
                    Text(text = stringResource(R.string.ram_whitelist_add_installed))
                }
            }
        }
    }
}
