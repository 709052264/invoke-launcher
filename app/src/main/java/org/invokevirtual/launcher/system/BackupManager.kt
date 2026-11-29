package org.invokevirtual.launcher.system

import android.content.Context
import android.net.Uri
import org.invokevirtual.launcher.data.*
import org.json.JSONArray
import org.json.JSONObject

object BackupManager {

    fun exportBackup(context: Context, uri: Uri, settings: LauncherSettings, blocks: List<CanvasBlock>): Boolean {
        return try {
            val root = JSONObject()
            
            // 1. 核心设置
            val settingsJson = JSONObject().apply {
                put("workspaceMode", settings.workspaceMode.name)
                put("darkMode", settings.darkMode.name)
                put("dynamicColor", settings.dynamicColor)
                put("iconStyle", settings.iconStyle.name)
                put("showLabels", settings.showLabels)
                put("showDock", settings.showDock)
                put("dockStyle", settings.dockStyle.name)
                put("hiddenPwaIds", settings.hiddenPwaIds.joinToString(","))
                
                // HiddenAppKeys 转成数组
                val hiddenAppsArray = JSONArray()
                settings.hiddenAppKeys.forEach { 
                    hiddenAppsArray.put("${it.packageName}|${it.className}|${it.userSerial}") 
                }
                put("hiddenAppKeys", hiddenAppsArray)
            }
            root.put("settings", settingsJson)

            // 2. 桌面布局 (CanvasBlocks)
            val blocksArray = JSONArray()
            blocks.forEach { block ->
                val b = JSONObject()
                b.put("id", block.id)
                b.put("type", block::class.simpleName)
                b.put("shape", block.shape.name)
                
                // 👇 使用 when 判断，正确获取 columns 和 heightDp
                when (block) {
                    is CanvasBlock.AppTile -> {
                        b.put("columns", block.effectiveColumns)
                        b.put("heightDp", block.effectiveHeightDp)
                        b.put("packageName", block.appKey.packageName)
                        b.put("className", block.appKey.className)
                        b.put("userSerial", block.appKey.userSerial)
                        b.put("tone", block.tone.name)
                    }
                    is CanvasBlock.ShortcutTile -> {
                        b.put("columns", block.effectiveColumns)
                        b.put("heightDp", block.effectiveHeightDp)
                        b.put("packageName", block.packageName)
                        b.put("shortcutId", block.shortcutId)
                        b.put("userSerial", block.userSerial)
                        b.put("label", block.label)
                    }
                    is CanvasBlock.FolderTile -> {
                        b.put("columns", block.effectiveColumns)
                        b.put("heightDp", block.effectiveHeightDp)
                        b.put("title", block.title)
                        val appsArray = JSONArray()
                        block.apps.forEach {
                            appsArray.put("${it.packageName}|${it.className}|${it.userSerial}")
                        }
                        b.put("apps", appsArray)
                    }
                    is CanvasBlock.SpacerBlock -> {
                        b.put("columns", block.effectiveColumns)
                        b.put("heightDp", block.effectiveHeightDp)
                    }
                    is CanvasBlock.WidgetBlock -> {
                        b.put("columns", block.effectiveColumns)
                        b.put("heightDp", block.effectiveHeightDp)
                        b.put("appWidgetId", block.appWidgetId) 
                    }
                }
                blocksArray.put(b)
            }
            root.put("blocks", blocksArray)

            context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                outputStream.write(root.toString(2).toByteArray())
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    data class RestoreResult(
        val settings: LauncherSettings?,
        val blocks: List<CanvasBlock>?
    )

    fun importBackup(context: Context, uri: Uri): RestoreResult {
        return try {
            val jsonString = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return RestoreResult(null, null)
            val root = JSONObject(jsonString)

            // 1. 恢复设置
            val settingsJson = root.optJSONObject("settings")
            val newSettings = settingsJson?.let {
                LauncherSettings(
                    workspaceMode = runCatching { WorkspaceMode.valueOf(it.getString("workspaceMode")) }.getOrDefault(WorkspaceMode.EVERYDAY),
                    darkMode = runCatching { DarkMode.valueOf(it.getString("darkMode")) }.getOrDefault(DarkMode.SYSTEM),
                    dynamicColor = it.optBoolean("dynamicColor", true),
                    iconStyle = runCatching { IconStyle.valueOf(it.getString("iconStyle")) }.getOrDefault(IconStyle.THEMED_MONOCHROME),
                    showLabels = it.optBoolean("showLabels", true),
                    showDock = it.optBoolean("showDock", true),
                    dockStyle = runCatching { DockStyle.valueOf(it.getString("dockStyle")) }.getOrDefault(DockStyle.TOOLBAR),
                    hiddenPwaIds = it.optString("hiddenPwaIds").split(",").filter { s -> s.isNotBlank() }.toSet(),
                    hiddenAppKeys = it.optJSONArray("hiddenAppKeys")?.let { arr ->
                        (0 until arr.length()).mapNotNull { i ->
                            val parts = arr.getString(i).split("|")
                            if (parts.size == 3) AppKey(parts[0], parts[1], parts[2].toLongOrNull() ?: 0L) else null
                        }.toSet()
                    } ?: emptySet()
                )
            }

            // 2. 恢复桌面布局
            val blocksArray = root.optJSONArray("blocks")
            val newBlocks = blocksArray?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    val b = arr.getJSONObject(i)
                    val id = b.getString("id")
                    val cols = b.optInt("columns", 1)
                    val heightDp = b.optInt("heightDp", 104)
                    val shape = runCatching { TileShapePreset.valueOf(b.getString("shape")) }.getOrDefault(TileShapePreset.SQUIRCLE)

                    when (b.getString("type")) {
                        "AppTile" -> CanvasBlock.AppTile(
                            id = id,
                            appKey = AppKey(b.getString("packageName"), b.getString("className"), b.getLong("userSerial")),
                            span = TileSpan.COMPACT,
                            shape = shape,
                            tone = runCatching { TileTone.valueOf(b.getString("tone")) }.getOrDefault(TileTone.SURFACE),
                            customColumns = cols,
                            customHeightDp = heightDp
                        )
                        "ShortcutTile" -> CanvasBlock.ShortcutTile(
                            id = id,
                            packageName = b.getString("packageName"),
                            shortcutId = b.getString("shortcutId"),
                            userSerial = b.getLong("userSerial"),
                            label = b.optString("label", "Shortcut"),
                            span = TileSpan.COMPACT,
                            shape = shape,
                            customColumns = cols,
                            customHeightDp = heightDp
                        )
                        "FolderTile" -> {
                            val appsArr = b.optJSONArray("apps")
                            val apps = (0 until (appsArr?.length() ?: 0)).mapNotNull { j ->
                                val parts = appsArr!!.getString(j).split("|")
                                if (parts.size == 3) AppKey(parts[0], parts[1], parts[2].toLongOrNull() ?: 0L) else null
                            }
                            CanvasBlock.FolderTile(
                                id = id,
                                title = b.optString("title", "Folder"),
                                apps = apps,
                                span = TileSpan.COMPACT,
                                shape = shape,
                                customColumns = cols,
                                customHeightDp = heightDp
                            )
                        }
                        "SpacerBlock" -> CanvasBlock.SpacerBlock(
                            id = id,
                            span = TileSpan.COMPACT,
                            shape = shape,
                            customColumns = cols,
                            customHeightDp = heightDp
                        )
                        // WidgetBlock 比较复杂，不同设备 AppWidgetId 不通用，建议略过或不恢复
                        else -> null
                    }
                }
            }

            RestoreResult(newSettings, newBlocks)
        } catch (e: Exception) {
            e.printStackTrace()
            RestoreResult(null, null)
        }
    }
}
