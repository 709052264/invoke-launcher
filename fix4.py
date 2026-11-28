from pathlib import Path

p = Path("app/src/main/java/org/invokevirtual/launcher/ui/home/InvokeDock.kt")
t = p.read_text(encoding="utf-8")


def sub_once(text, old, new, what):
    assert text.count(old) == 1, f"{what}: 期望匹配 1 处，实际 {text.count(old)} 处"
    return text.replace(old, new)


# 1) 新增常量：dock 左右额外缩进（0 = 和上面的小组件、时间同宽）
t = sub_once(
    t,
    "private val DockHeight = 104.dp\n",
    "private val DockHeight = 104.dp\n\n"
    "/** dock 相对主界面内容区的左右额外缩进：0 表示和小组件同宽，想窄一点就调大 */\n"
    "private val DockHorizontalInset = 0.dp\n",
    "DockHorizontalInset 常量",
)

# 2) 去掉 TOOLBAR 分支里写死的 16dp 左右缩进
t = sub_once(
    t,
    "                            .align(Alignment.BottomCenter)\n"
    "                            .padding(horizontal = 16.dp)\n"
    "                            .padding(bottom = 12.dp)\n"
    "                            .then(if (compactDock) Modifier else Modifier.fillMaxWidth())\n",
    "                            .align(Alignment.BottomCenter)\n"
    "                            .padding(horizontal = DockHorizontalInset)\n"
    "                            .padding(bottom = 12.dp)\n"
    "                            .then(if (compactDock) Modifier else Modifier.fillMaxWidth())\n",
    "TOOLBAR 的左右缩进",
)

p.write_text(t, encoding="utf-8")
print("OK")