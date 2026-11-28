import re
from pathlib import Path

# ---------------------------------------------------------------
# 1) AndroidManifest.xml：补上卸载 App 需要的权限
# ---------------------------------------------------------------
mp = Path("app/src/main/AndroidManifest.xml")
m = mp.read_text(encoding="utf-8")
PERM = "android.permission.REQUEST_DELETE_PACKAGES"
if PERM in m:
    print("Manifest: 已经有 REQUEST_DELETE_PACKAGES，未修改")
else:
    assert m.count("<application") == 1, "Manifest: 找不到唯一的 <application"
    line = f'    <uses-permission android:name="{PERM}" />\n\n'
    i = m.index("<application")
    i = m.rfind("\n", 0, i) + 1                 # 回到 <application 所在行的行首
    m = m[:i] + line + m[i:]
    mp.write_text(m, encoding="utf-8")
    print("Manifest: 已添加 REQUEST_DELETE_PACKAGES")

# ---------------------------------------------------------------
# 2) InvokeSheet.kt：只有一个筛选项（All）时不显示筛选条
# ---------------------------------------------------------------
sp = Path("app/src/main/java/org/invokevirtual/launcher/ui/invoke/InvokeSheet.kt")
t = sp.read_text(encoding="utf-8")

head = "    val filterStrip: @Composable () -> Unit = {\n        InvokeFilterStrip(\n"
if "不显示筛选条" in t:
    print("InvokeSheet: 已经改过，未修改")
else:
    assert t.count(head) == 1, f"filterStrip: 期望匹配 1 处，实际 {t.count(head)} 处"
    call_start = t.index(head) + len("    val filterStrip: @Composable () -> Unit = {\n")
    open_paren = t.index("(", call_start)
    depth, j = 0, open_paren
    while True:
        c = t[j]
        if c in "({":
            depth += 1
        elif c in ")}":
            depth -= 1
            if depth == 0:
                break
        j += 1
    call = t[call_start:j + 1]                   # 整个 InvokeFilterStrip(...) 调用
    indented = "\n".join(("    " + ln if ln.strip() else ln) for ln in call.split("\n"))
    wrapped = (
        "        // 只有一个筛选项（All）时不显示筛选条；出现第二个（Work / Private space）才显示\n"
        "        if (uiState.hasWorkApps) {\n"
        + indented + "\n"
        "        }"
    )
    t = t[:call_start] + wrapped + t[j + 1:]
    sp.write_text(t, encoding="utf-8")
    print("InvokeSheet: 已修改")