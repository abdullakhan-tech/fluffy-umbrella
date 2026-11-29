package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.domain.UiState
import com.example.ui.components.CyberActionButton
import com.example.ui.components.CyberCard
import com.example.ui.components.CyberCardHeader
import com.example.ui.components.CyberIconBadge
import com.example.ui.components.CyberSectionTitle
import com.example.ui.components.CyberSecondaryButton
import com.example.ui.theme.LocalCyberColors

private const val MAX_ARTIFACT_SOURCE_CHARS = 60_000

private const val SAMPLE_ARTIFACT_HTML = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Zaythar Focus Board</title>
<style>
:root{color-scheme:dark;--bg:#0b1020;--panel:#151e35;--line:#293653;--violet:#9d7cff;--cyan:#60e5ed;--text:#f4f6ff;--muted:#a8b2ca}
*{box-sizing:border-box}body{margin:0;background:radial-gradient(circle at 12% 0%,#29204b 0,transparent 36%),var(--bg);color:var(--text);font:15px/1.5 system-ui,-apple-system,Segoe UI,sans-serif;padding:24px}
main{max-width:880px;margin:auto}.eyebrow{letter-spacing:.16em;color:var(--cyan);font-size:11px;font-weight:800}.top{display:flex;justify-content:space-between;align-items:center;gap:16px;flex-wrap:wrap}h1{font-size:clamp(28px,6vw,48px);line-height:1.05;margin:10px 0}p{color:var(--muted)}.pill{border:1px solid var(--line);border-radius:999px;padding:7px 12px;color:var(--cyan);font-size:12px}
.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(180px,1fr));gap:12px;margin:22px 0}.stat,.board{background:linear-gradient(145deg,#1a2542,#11192d);border:1px solid var(--line);border-radius:18px;padding:16px}.stat strong{display:block;font-size:28px}.stat span{color:var(--muted);font-size:12px}.board h2{margin:0 0 12px;font-size:18px}
form{display:flex;gap:8px;flex-wrap:wrap}input{flex:1;min-width:160px;background:#0d1529;color:var(--text);border:1px solid var(--line);border-radius:10px;padding:12px;font:inherit}button{border:0;border-radius:10px;padding:11px 15px;background:linear-gradient(120deg,var(--violet),#6c67d9);color:white;font-weight:800;cursor:pointer}button:focus-visible,input:focus-visible{outline:3px solid var(--cyan);outline-offset:3px}
ul{padding:0;list-style:none;display:grid;gap:9px;margin:14px 0 0}.task{display:flex;align-items:center;gap:10px;background:#111a30;border:1px solid var(--line);padding:10px 12px;border-radius:11px}.task label{flex:1}.task.done label{text-decoration:line-through;color:var(--muted)}.task button{padding:6px 9px;background:#293653}.footer{font-size:12px;margin-top:16px;color:var(--muted)}
@media(max-width:520px){body{padding:16px}.grid{grid-template-columns:1fr 1fr}}
</style>
</head>
<body>
<main>
<div class="top"><div><div class="eyebrow">ZAYTHAR AI · ARTIFACT DEMO</div><h1>Your Focus Board</h1><p>A small interactive artifact. Add tasks, complete them, and watch the counters update.</p></div><span class="pill">LIVE PREVIEW · EDITABLE</span></div>
<section class="grid" aria-label="Task summary">
<div class="stat"><strong id="total">3</strong><span>TOTAL TASKS</span></div>
<div class="stat"><strong id="done">1</strong><span>COMPLETED</span></div>
<div class="stat"><strong id="left">2</strong><span>REMAINING</span></div>
</section>
<section class="board">
<h2>Today’s priorities</h2>
<form id="taskForm"><input id="taskInput" aria-label="New task" placeholder="Add a new priority…" maxlength="90"><button type="submit">ADD TASK</button></form>
<ul id="taskList">
<li class="task done"><label>Review the project brief</label><button type="button" aria-label="Reopen task">UNDO</button></li>
<li class="task"><label>Polish the assistant workspace</label><button type="button" aria-label="Complete task">DONE</button></li>
<li class="task"><label>Test the mobile preview</label><button type="button" aria-label="Complete task">DONE</button></li>
</ul>
</section>
<div class="footer" id="feedback" aria-live="polite">Demo data runs locally in this preview. No server or account is required.</div>
</main>
<script>
(function(){
 const list=document.getElementById('taskList');
 const form=document.getElementById('taskForm');
 const input=document.getElementById('taskInput');
 const feedback=document.getElementById('feedback');
 function refresh(){
  const items=Array.from(list.querySelectorAll('.task'));
  const completed=items.filter(item=>item.classList.contains('done')).length;
  document.getElementById('total').textContent=String(items.length);
  document.getElementById('done').textContent=String(completed);
  document.getElementById('left').textContent=String(items.length-completed);
 }
 function wire(item){
  const button=item.querySelector('button');
  button.addEventListener('click',function(){
   const done=item.classList.toggle('done');
   button.textContent=done?'UNDO':'DONE';
   button.setAttribute('aria-label',done?'Reopen task':'Complete task');
   feedback.textContent=done?'Task marked complete.':'Task reopened.';
   refresh();
  });
 }
 Array.from(list.querySelectorAll('.task')).forEach(wire);
 form.addEventListener('submit',function(event){
  event.preventDefault();
  const value=input.value.trim();
  if(!value){feedback.textContent='Enter a task first.';return;}
  const item=document.createElement('li');
  item.className='task';
  const label=document.createElement('label');
  label.textContent=value;
  const button=document.createElement('button');
  button.type='button';button.textContent='DONE';button.setAttribute('aria-label','Complete task');
  item.appendChild(label);item.appendChild(button);list.appendChild(item);
  input.value='';wire(item);feedback.textContent='Task added to your board.';refresh();
 });
 refresh();
})();
</script>
</body>
</html>"""

private enum class ArtifactTab(val label: String) {
    PREVIEW("Preview"),
    SOURCE("Source")
}

@Composable
fun ArtifactsScreen(
    generationState: UiState<String>,
    onGenerateArtifact: (String) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val cyber = LocalCyberColors.current
    var prompt by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf(SAMPLE_ARTIFACT_HTML) }
    var selectedTab by rememberSaveable { mutableStateOf(ArtifactTab.PREVIEW.name) }
    val activeTab = ArtifactTab.valueOf(selectedTab)
    val isGenerating = generationState is UiState.Loading

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            val saved = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(source.toByteArray(Charsets.UTF_8))
                } ?: error("The selected storage location could not be opened.")
            }
            onToast(if (saved.isSuccess) "HTML artifact exported." else "Could not export the HTML artifact.")
        }
    }

    LaunchedEffect(generationState) {
        val generated = (generationState as? UiState.Success)?.data
        if (!generated.isNullOrBlank()) {
            source = generated.take(MAX_ARTIFACT_SOURCE_CHARS)
            selectedTab = ArtifactTab.PREVIEW.name
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            CyberSectionTitle(
                eyebrow = "EDITABLE AI WORKSPACE",
                titlePrefix = "AI",
                titleAccent = "Artifacts",
                trailing = {
                    Text(
                        text = "SOURCE + LIVE PREVIEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = cyber.cyberGreen
                    )
                }
            )
        }

        item {
            CyberCard(modifier = Modifier.fillMaxWidth(), highlighted = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CyberIconBadge(
                        icon = Icons.Rounded.AutoAwesome,
                        contentDescription = "AI artifact builder",
                        sizeDp = 50.dp,
                        iconSizeDp = 26.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Build something you can actually use",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Generate a self-contained web app, edit its HTML/CSS/JavaScript, preview interactions, then export the file.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { if (it.length <= 4000) prompt = it },
                    label = { Text("WHAT SHOULD ZAYTHAR BUILD?") },
                    placeholder = { Text("Example: Create a polished expense tracker with categories, totals and a working add transaction form…") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("artifact_prompt_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                CyberActionButton(
                    text = if (isGenerating) "BUILDING ARTIFACT…" else "GENERATE INTERACTIVE ARTIFACT",
                    onClick = { onGenerateArtifact(prompt.trim()) },
                    enabled = prompt.isNotBlank() && !isGenerating,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "generate_artifact_button"
                )
                when (generationState) {
                    is UiState.Loading -> {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.padding(4.dp), strokeWidth = 2.dp)
                            Text("Generating HTML, styles and working interactions…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    is UiState.Error -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = generationState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    else -> Unit
                }
            }
        }

        item {
            CyberCard(modifier = Modifier.fillMaxWidth()) {
                CyberCardHeader(
                    title = "ARTIFACT WORKSPACE",
                    badge = if (activeTab == ArtifactTab.PREVIEW) "LIVE SANDBOX" else "HTML SOURCE"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ArtifactTabChip(
                        tab = ArtifactTab.PREVIEW,
                        selected = activeTab == ArtifactTab.PREVIEW,
                        onClick = { selectedTab = ArtifactTab.PREVIEW.name },
                        modifier = Modifier.weight(1f)
                    )
                    ArtifactTabChip(
                        tab = ArtifactTab.SOURCE,
                        selected = activeTab == ArtifactTab.SOURCE,
                        onClick = { selectedTab = ArtifactTab.SOURCE.name },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (activeTab == ArtifactTab.PREVIEW) {
                    ArtifactWebPreview(
                        html = source,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(520.dp)
                            .testTag("artifact_preview_container")
                    )
                } else {
                    OutlinedTextField(
                        value = source,
                        onValueChange = { updated ->
                            if (updated.length <= MAX_ARTIFACT_SOURCE_CHARS) {
                                source = updated
                            } else {
                                onToast("Artifact source is limited to 60,000 characters.")
                            }
                        },
                        label = { Text("EDIT HTML / CSS / JAVASCRIPT") },
                        minLines = 18,
                        maxLines = 30,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("artifact_source_editor")
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CyberSecondaryButton(
                        text = "COPY SOURCE",
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            if (clipboard != null) {
                                clipboard.setPrimaryClip(ClipData.newPlainText("Zaythar HTML Artifact", source))
                                onToast("Artifact source copied.")
                            } else {
                                onToast("Clipboard is unavailable.")
                            }
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "artifact_copy_source_button"
                    )
                    CyberSecondaryButton(
                        text = "EXPORT HTML",
                        onClick = { exportLauncher.launch("zaythar-artifact.html") },
                        modifier = Modifier.weight(1f),
                        testTag = "artifact_export_button"
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                CyberSecondaryButton(
                    text = "RESTORE WORKING DEMO",
                    onClick = {
                        source = SAMPLE_ARTIFACT_HTML
                        selectedTab = ArtifactTab.PREVIEW.name
                        onToast("Interactive focus-board demo restored.")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "artifact_restore_demo_button"
                )
            }
        }

        item {
            Text(
                text = "Preview safety: scripts run only inside an isolated WebView. Local files, content URIs, external navigation and network connections are blocked in the preview.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun ArtifactTabChip(
    tab: ArtifactTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cyber = LocalCyberColors.current
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag("artifact_tab_${tab.name.lowercase()}"),
        color = if (selected) cyber.accent.copy(alpha = 0.20f) else cyber.panelElevated,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, if (selected) cyber.accent else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tab.label.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) cyber.accentSoft else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ArtifactWebPreview(
    html: String,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = false
                settings.databaseEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.allowFileAccessFromFileURLs = false
                settings.allowUniversalAccessFromFileURLs = false
                settings.blockNetworkLoads = true
                settings.saveFormData = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: android.webkit.WebResourceRequest?
                    ): Boolean = true
                }
            }
        },
        update = { webView ->
            val safeHtml = applyArtifactPreviewPolicy(html)
            if (webView.tag != safeHtml) {
                webView.tag = safeHtml
                webView.loadDataWithBaseURL(
                    "https://artifacts.zaythar.local/",
                    safeHtml,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        }
    )
}

private fun applyArtifactPreviewPolicy(rawHtml: String): String {
    val policy = """<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src data: blob:; style-src 'unsafe-inline'; script-src 'unsafe-inline'; font-src data:; connect-src 'none'; media-src data: blob:; frame-src 'none'; form-action 'none'; base-uri 'none'; object-src 'none';">"""
    val head = Regex("<head[^>]*>", RegexOption.IGNORE_CASE)
    val match = head.find(rawHtml)
    return if (match != null) {
        rawHtml.replaceRange(match.range.last + 1, match.range.last + 1, policy)
    } else {
        "<!doctype html><html><head><meta charset=\"utf-8\">$policy</head><body>$rawHtml</body></html>"
    }
}
