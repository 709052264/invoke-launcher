import re
from pathlib import Path

BASE = Path("app/src/main/java/org/invokevirtual/launcher")
files = {}


def load(rel):
    files[rel] = (BASE / rel).read_text(encoding="utf-8")


def cnt(text, s):
    return text.count(s)


def remove_once(rel, s, what):
    t = files[rel]
    assert cnt(t, s) == 1, f"{rel} / {what}: 期望匹配 1 处，实际 {cnt(t, s)} 处"
    files[rel] = t.replace(s, "")


def remove_n(rel, s, n, what):
    t = files[rel]
    assert cnt(t, s) == n, f"{rel} / {what}: 期望匹配 {n} 处，实际 {cnt(t, s)} 处"
    files[rel] = t.replace(s, "")


def replace_once(rel, old, new, what):
    t = files[rel]
    assert cnt(t, old) == 1, f"{rel} / {what}: 期望匹配 1 处，实际 {cnt(t, old)} 处"
    files[rel] = t.replace(old, new)


def regex_once(rel, pattern, repl, what, flags=re.S):
    t = files[rel]
    found = re.findall(pattern, t, flags)
    assert len(found) == 1, f"{rel} / {what}: 期望匹配 1 处，实际 {len(found)} 处"
    files[rel] = re.sub(pattern, repl, t, count=1, flags=flags)


def match_brace(t, j):
    """j 指向 '{'，返回与之配对的 '}' 位置"""
    depth = 0
    while True:
        c = t[j]
        if c == "{":
            depth += 1
        elif c == "}":
            depth -= 1
            if depth == 0:
                return j
        j += 1


for rel in (
    "ui/invoke/InvokeViewModel.kt",
    "ui/invoke/InvokeSheet.kt",
    "ui/home/HomeCanvas.kt",
    "ui/components/AppActionSheet.kt",
    "data/LauncherSettings.kt",
    "MainActivity.kt",
):
    load(rel)

# =============================================================
# 1) InvokeViewModel.kt
#    "固定"的数据流换成"隐藏的 App"数据流，占用 combine 里同一个下标 6，其他下标不用动
# =============================================================
vm = "ui/invoke/InvokeViewModel.kt"
remove_once(vm, '    PINNED("Pinned"),\n', "enum PINNED")
remove_once(
    vm,
    "    val pinnedDrawerApps: List<InstalledApp> = emptyList(),\n"
    "    val pinnedDrawerKeys: Set<AppKey> = emptySet(),\n",
    "UiState 字段",
)
replace_once(
    vm,
    "    private val pinnedDrawerKeysFlow: StateFlow<List<AppKey>> = settingsStore.settings\n"
    "        .map { it.pinnedDrawerApps }\n"
    "        .distinctUntilChanged()\n"
    "        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())\n",
    "    private val hiddenAppKeysFlow: StateFlow<Set<AppKey>> = settingsStore.settings\n"
    "        .map { it.hiddenAppKeys }\n"
    "        .distinctUntilChanged()\n"
    "        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())\n",
    "pinnedDrawerKeysFlow",
)
replace_once(vm, "        pinnedDrawerKeysFlow,\n    ) { values ->", "        hiddenAppKeysFlow,\n    ) { values ->", "combine 参数")
regex_once(
    vm,
    r'        @Suppress\("UNCHECKED_CAST"\)\s*\n\s*val pinnedDrawerOrder = values\[6\] as List<AppKey>\s*\n'
    r"\s*val appsByKey = allApps\.associateBy \{ it\.key \}\n"
    r"\s*val pinnedDrawerApps = [^\n]*\n\s*val pinnedDrawerKeys = [^\n]*\n",
    '        @Suppress("UNCHECKED_CAST")\n        val hiddenAppKeys = values[6] as Set<AppKey>\n',
    "values[6]",
)
remove_once(vm, "            InvokeFilter.PINNED -> pinnedDrawerApps\n", "when PINNED")
replace_once(
    vm,
    "InvokeSearchEngine.groupAppsByLetter(filteredByCategory)",
    "InvokeSearchEngine.groupAppsByLetter(filteredByCategory.filter { it.key !in hiddenAppKeys })",
    "sections 过滤隐藏的 App",
)
remove_once(
    vm,
    "            pinnedDrawerApps = pinnedDrawerApps,\n            pinnedDrawerKeys = pinnedDrawerKeys,\n",
    "UiState 构造",
)

# =============================================================
# 2) LauncherSettings.kt
# =============================================================
ls = "data/LauncherSettings.kt"
remove_once(ls, "    val pinnedDrawerApps: List<AppKey> = emptyList(),\n", "字段")
remove_once(ls, '        val PINNED_DRAWER_APPS = stringPreferencesKey("pinned_drawer_apps")\n', "Key")
remove_once(
    ls,
    "            pinnedDrawerApps = decodeAppKeys(prefs[Keys.PINNED_DRAWER_APPS].orEmpty()),\n",
    "读取",
)
regex_once(ls, r"    suspend fun togglePinnedDrawerApp\(appKey: AppKey\) \{\n.*?\n    \}\n\n", "", "togglePinnedDrawerApp")

# =============================================================
# 3) InvokeSheet.kt
# =============================================================
sh = "ui/invoke/InvokeSheet.kt"
regex_once(sh, r"    // 3\. Pinned 状态计算\n.*?\n    \}\n\n", "", "Pinned 状态计算")
replace_once(
    sh,
    "remember(allLetters, uiState.sections, shortcutsByLetter, browsePinnedItemCount) {",
    "remember(allLetters, uiState.sections, shortcutsByLetter) {",
    "sectionStartIndices key",
)
replace_once(sh, "var itemIndex = browsePinnedItemCount\n", "var itemIndex = 0\n", "itemIndex 起点")
replace_once(
    sh,
    "    val isPinnedFilterBrowse = !uiState.isSearching && uiState.activeFilter == InvokeFilter.PINNED\n"
    "    val showScrubber = !uiState.isSearching && !isPinnedFilterBrowse && scrubberLetters.size >= 3\n",
    "    val showScrubber = !uiState.isSearching && scrubberLetters.size >= 3\n",
    "showScrubber",
)

# 3a-前) 先删掉调用处的参数（下一步会改动缩进）
remove_once(
    sh,
    "                                        isPinnedInDrawer = app.key in uiState.pinnedDrawerKeys,\n",
    "InvokeAppRow 调用参数",
)

# 3a) 去掉 if (isPinnedFilterBrowse) { ... } else { ... } 外壳，只保留 else 里的内容（并删掉其中的 Pinned 区块）
t = files[sh]
marker = "                    if (isPinnedFilterBrowse) {\n"
assert t.count(marker) == 1, "isPinnedFilterBrowse 分支: 期望匹配 1 处"
s = t.index(marker)
open1 = s + len(marker) - 2
close1 = match_brace(t, open1)
assert t[close1 + 1:close1 + 8] == " else {", "isPinnedFilterBrowse 后面不是 else"
open2 = t.index("{", close1)
close2 = match_brace(t, open2)
body = t[open2 + 1:close2]

body = re.sub(r"\n *// 👇 核心合并渲染逻辑 👇", "", body, count=1)
pin_marker = "                        if (showPinnedSectionInBrowse) {\n"
assert body.count(pin_marker) == 1, "showPinnedSectionInBrowse 区块: 期望匹配 1 处"
ps = body.index(pin_marker)
pe = match_brace(body, ps + len(pin_marker) - 2)
body = body[:ps] + body[pe + 1:]
body = body.lstrip("\n").lstrip(" ")             # 开头的换行和缩进
body = "\n".join(line[4:] if line.startswith("    ") else line for line in body.split("\n"))
body = body.rstrip()                             # 结尾的空白行
body = re.sub(r"\n{3,}", "\n\n", body)
files[sh] = t[:s] + "                    " + body.lstrip() + t[close2 + 1:]

replace_once(
    sh,
    "private fun InvokeAppRow(\n    app: InstalledApp,\n    isPinnedInDrawer: Boolean,\n",
    "private fun InvokeAppRow(\n    app: InstalledApp,\n",
    "InvokeAppRow 形参",
)
remove_once(
    sh,
    "            isPinnedInDrawer -> {\n"
    "                {\n"
    "                    Icon(\n"
    "                        imageVector = InvokeIcons.Pin,\n"
    '                        contentDescription = "Pinned in drawer",\n'
    "                        tint = MaterialTheme.colorScheme.primary,\n"
    "                        modifier = Modifier.size(18.dp),\n"
    "                    )\n"
    "                }\n"
    "            }\n",
    "行尾的图钉图标",
)
regex_once(sh, r"@Composable\nprivate fun EmptyPinnedCard\(.*?\n\}\n\n", "", "EmptyPinnedCard")
replace_once(
    sh,
    "listOf(InvokeFilter.ALL, InvokeFilter.PINNED, InvokeFilter.WORK)",
    "listOf(InvokeFilter.ALL, InvokeFilter.WORK)",
    "筛选条 (有工作 App)",
)
replace_once(sh, "listOf(InvokeFilter.ALL, InvokeFilter.PINNED)", "listOf(InvokeFilter.ALL)", "筛选条 (无工作 App)")
remove_once(
    sh,
    "            pinnedDrawerApps = listOf(sampleApps[4], sampleApps[2]),\n"
    "            pinnedDrawerKeys = setOf(sampleApps[4].key, sampleApps[2].key),\n",
    "预览数据",
)

# =============================================================
# 4) HomeCanvas.kt
# =============================================================
hc = "ui/home/HomeCanvas.kt"
remove_once(hc, "    onTogglePinInDrawer: (AppKey) -> Unit = {},\n", "参数")
remove_once(hc, "            isPinnedInDrawer = targetApp.key in invokeUiState.pinnedDrawerKeys,\n", "isPinnedInDrawer")
remove_once(
    hc,
    "            onTogglePinInDrawer = {\n                onTogglePinInDrawer(targetApp.key)\n            },\n",
    "onTogglePinInDrawer",
)

# =============================================================
# 5) AppActionSheet.kt
# =============================================================
aa = "ui/components/AppActionSheet.kt"
remove_n(aa, "    isPinnedInDrawer: Boolean = false,\n", 2, "isPinnedInDrawer 形参")
remove_n(aa, "    onTogglePinInDrawer: (() -> Unit)? = null,\n", 2, "onTogglePinInDrawer 形参")
remove_once(aa, "            isPinnedInDrawer = isPinnedInDrawer,\n", "传参 isPinnedInDrawer")
remove_once(
    aa,
    "            onTogglePinInDrawer = onTogglePinInDrawer?.let { toggle ->\n"
    "                {\n"
    "                    toggle()\n"
    "                    onDismiss()\n"
    "                }\n"
    "            },\n",
    "传参 onTogglePinInDrawer",
)
t = files[aa]
m = "            if (onTogglePinInDrawer != null) {\n"
assert t.count(m) == 1, "菜单里的 Pin 行: 期望匹配 1 处"
a = t.index(m)
b = match_brace(t, a + len(m) - 2)
files[aa] = t[:a] + t[b + 2:]          # 连同结尾的换行一起删
remove_once(aa, "                    onTogglePinInDrawer = {},\n", "预览")

# =============================================================
# 6) MainActivity.kt
# =============================================================
remove_once(
    "MainActivity.kt",
    "                        onTogglePinInDrawer = { appKey ->\n"
    "                            scope.launch { container.settingsStore.togglePinnedDrawerApp(appKey) }\n"
    "                        },\n",
    "MainActivity 接线",
)

# ---- 全部断言通过后再统一写盘 ----
for rel, text in files.items():
    (BASE / rel).write_text(text, encoding="utf-8")
print("OK")

left = []
for rel, text in files.items():
    for k, line in enumerate(text.split("\n"), 1):
        if re.search(r"inned|PinInDrawer|INNED", line):
            left.append(f"{rel}:{k}: {line.strip()[:110]}")
print("仍含 pinned 字样的行:", len(left))
for l in left:
    print("  ", l)