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
            
            // 1. 核心设置全量打包
            val settingsJson = JSONObject().apply {
                put("workspaceMode", settings.workspaceMode.name)
                put("darkMode", settings.darkMode.name)
                put("dynamicColor", settings.dynamicColor)
                put("palette", settings.palette.name)
                put("customSeedArgb", settings.customSeedArgb ?: JSONObject.NULL)
                put("amoledBlack", settings.amoledBlack)
                put("expressiveMotion", settings.expressiveMotion)
                
                put("showClock", settings.showClock)
                put("clockStyle", settings.clockStyle.name)
                put("clockSize", settings.clockSize.name)
                put("clockAlignment", settings.clockAlignment.name)
                put("clockTone", settings.clockTone.name)
                put("clockCustomColorArgb", settings.clockCustomColorArgb ?: JSONObject.NULL)
                put("clockShape", settings.clockShape.name)
                put("clock24Hour", settings.clock24Hour)
                put("showClockSeconds", settings.showClockSeconds)
                put("showClockAmPm", settings.showClockAmPm)
                put("showClockDate", settings.showClockDate)
                put("showClockModeBadge", settings.showClockModeBadge)
                put("showGlanceBattery", settings.showGlanceBattery)
                put("showGlanceAlarm", settings.showGlanceAlarm)
                
                put("fontPreset", settings.fontPreset.name)
                put("iconStyle", settings.iconStyle.name)
                put("showLabels", settings.showLabels)
                
                put("showDock", settings.showDock)
                put("dockStyle", settings.dockStyle.name)
                put("showDockModeButton", settings.showDockModeButton)
                // 序列化 Dock Apps
                val dockAppsArray = JSONArray()
                settings.dockApps.forEach { dockAppsArray.put("${it.packageName}|${it.className}|${it.userSerial}") }
                put("dockApps", dockAppsArray)
                
                // 序列化 Pinned Apps
                val pinnedArray = JSONArray()
                settings.pinnedDrawerApps.forEach { pinnedArray.put("${it.packageName}|${it.className}|${it.userSerial}") }
                put("pinnedDrawerApps", pinnedArray)

                put("drawerTransparency", settings.drawerTransparency)
                put("bottomSearchBar", settings.bottomSearchBar)
                put("doubleTapToSleep", settings.doubleTapToSleep)
                put("badgeStyle", settings.badgeStyle.name)
                
                put("hiddenPwaIds", settings.hiddenPwaIds.joinToString(","))
                val hiddenAppsArray = JSONArray()
                settings.hiddenAppKeys.forEach { hiddenAppsArray.put("${it.packageName}|${it.className}|${it.userSerial}") }
                put("hiddenAppKeys", hiddenAppsArray)
            }
            root.put("settings", settingsJson)

            // 2. 桌面布局打包
            val blocksArray = JSONArray()
            blocks.forEach { block ->
                val b = JSONObject()
                b.put("id", block.id)
                b.put("type", block::class.simpleName)
                b.put("shape", block.shape.name)
                
                when (block) {
                    is CanvasBlock.AppTile -> {
                        b.put("columns", block.effectiveColumns)
                        b.put("heightDp", block.effectiveHeightDp)
                        b.put("packageName", block.appKey.packageName)
                        b.put("className", block.appKey.className)
                        b.put("userSerial", block.appKey.userSerial)
                        b.put("tone", block.tone.name)
                        b.put("customBgArgb", block.customBgArgb ?: JSONObject.NULL)
                    }
                    is CanvasBlock.ShortcutTile -> {
                        b.put("columns", block.effectiveColumns)
                        b.put("heightDp", block.effectiveHeightDp)
                        b.put("packageName", block.packageName)
                        b.put("shortcutId", block.shortcutId)
                        b.put("userSerial", block.userSerial)
                        b.put("label", block.label)
                        b.put("tone", block.tone.name)
                        b.put("customBgArgb", block.customBgArgb ?: JSONObject.NULL)
                    }
                    is CanvasBlock.FolderTile -> {
                        b.put("columns", block.effectiveColumns)
                        b.put("heightDp", block.effectiveHeightDp)
                        b.put("title", block.title)
                        b.put("tone", block.tone.name)
                        b.put("layoutMode", block.layoutMode.name)
                        b.put("gridColumns", block.gridColumns)
                        
                        val appsArray = JSONArray()
                        block.apps.forEach { appsArray.put("${it.packageName}|${it.className}|${it.userSerial}") }
                        b.put("apps", appsArray)
                        
                        val itemsArray = JSONArray()
                        block.items.forEach { item ->
                            val i = JSONObject()
                            if (item is FolderItem.AppItem) {
                                i.put("type", "App")
                                i.put("id", item.id)
                                i.put("packageName", item.appKey.packageName)
                                i.put("className", item.appKey.className)
                                i.put("userSerial", item.appKey.userSerial)
                                i.put("span", item.span.name)
                                i.put("shape", item.shape.name)
                            } else if (item is FolderItem.SpacerItem) {
                                i.put("type", "Spacer")
                                i.put("id", item.id)
                                i.put("span", item.span.name)
                            }
                            itemsArray.put(i)
                        }
                        b.put("items", itemsArray)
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

    data class RestoreResult(val settings: LauncherSettings?, val blocks: List<CanvasBlock>?)

    fun importBackup(context: Context, uri: Uri): RestoreResult {
        return try {
            val jsonString = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return RestoreResult(null, null)
            val root = JSONObject(jsonString)

            fun parseAppKeyArray(arr: JSONArray?): List<AppKey> {
                if (arr == null) return emptyList()
                return (0 until arr.length()).mapNotNull { i ->
                    val parts = arr.getString(i).split("|")
                    if (parts.size == 3) AppKey(parts[0], parts[1], parts[2].toLongOrNull() ?: 0L) else null
                }
            }

            // 1. 恢复设置
            val settingsJson = root.optJSONObject("settings")
            val newSettings = settingsJson?.let {
                LauncherSettings(
                    workspaceMode = runCatching { WorkspaceMode.valueOf(it.getString("workspaceMode")) }.getOrDefault(WorkspaceMode.EVERYDAY),
                    darkMode = runCatching { DarkMode.valueOf(it.getString("darkMode")) }.getOrDefault(DarkMode.SYSTEM),
                    dynamicColor = it.optBoolean("dynamicColor", true),
                    palette = runCatching { ExpressivePalette.valueOf(it.getString("palette")) }.getOrDefault(ExpressivePalette.TANGERINE),
                    customSeedArgb = if (it.isNull("customSeedArgb")) null else it.optInt("customSeedArgb"),
                    amoledBlack = it.optBoolean("amoledBlack", false),
                    expressiveMotion = it.optBoolean("expressiveMotion", true),
                    
                    showClock = it.optBoolean("showClock", true),
                    clockStyle = runCatching { ClockStyle.valueOf(it.getString("clockStyle")) }.getOrDefault(ClockStyle.EDITORIAL_STACKED),
                    clockSize = runCatching { ClockSize.valueOf(it.getString("clockSize")) }.getOrDefault(ClockSize.STANDARD),
                    clockAlignment = runCatching { ClockAlignment.valueOf(it.getString("clockAlignment")) }.getOrDefault(ClockAlignment.START),
                    clockTone = runCatching { TileTone.valueOf(it.getString("clockTone")) }.getOrDefault(TileTone.PRIMARY),
                    clockCustomColorArgb = if (it.isNull("clockCustomColorArgb")) null else it.optInt("clockCustomColorArgb"),
                    clockShape = runCatching { TileShapePreset.valueOf(it.getString("clockShape")) }.getOrDefault(TileShapePreset.COOKIE),
                    clock24Hour = it.optBoolean("clock24Hour", true),
                    showClockSeconds = it.optBoolean("showClockSeconds", false),
                    showClockAmPm = it.optBoolean("showClockAmPm", false),
                    showClockDate = it.optBoolean("showClockDate", true),
                    showClockModeBadge = it.optBoolean("showClockModeBadge", false),
                    showGlanceBattery = it.optBoolean("showGlanceBattery", true),
                    showGlanceAlarm = it.optBoolean("showGlanceAlarm", true),
                    
                    fontPreset = runCatching { LauncherFontPreset.valueOf(it.getString("fontPreset")) }.getOrDefault(LauncherFontPreset.BRICOLAGE),
                    iconStyle = runCatching { IconStyle.valueOf(it.getString("iconStyle")) }.getOrDefault(IconStyle.THEMED_MONOCHROME),
                    showLabels = it.optBoolean("showLabels", true),
                    
                    showDock = it.optBoolean("showDock", true),
                    dockStyle = runCatching { DockStyle.valueOf(it.getString("dockStyle")) }.getOrDefault(DockStyle.TOOLBAR),
                    showDockModeButton = it.optBoolean("showDockModeButton", true),
                    dockApps = parseAppKeyArray(it.optJSONArray("dockApps")),
                    pinnedDrawerApps = parseAppKeyArray(it.optJSONArray("pinnedDrawerApps")),
                    
                    drawerTransparency = it.optDouble("drawerTransparency", 0.0).toFloat(),
                    bottomSearchBar = it.optBoolean("bottomSearchBar", false),
                    doubleTapToSleep = it.optBoolean("doubleTapToSleep", false),
                    badgeStyle = runCatching { BadgeStyle.valueOf(it.getString("badgeStyle")) }.getOrDefault(BadgeStyle.OFF),
                    
                    hiddenPwaIds = it.optString("hiddenPwaIds").split(",").filter { s -> s.isNotBlank() }.toSet(),
                    hiddenAppKeys = parseAppKeyArray(it.optJSONArray("hiddenAppKeys")).toSet()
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
                            customHeightDp = heightDp,
                            customBgArgb = if (b.isNull("customBgArgb")) null else b.optInt("customBgArgb")
                        )
                        "ShortcutTile" -> CanvasBlock.ShortcutTile(
                            id = id,
                            packageName = b.getString("packageName"),
                            shortcutId = b.getString("shortcutId"),
                            userSerial = b.getLong("userSerial"),
                            label = b.optString("label", "Shortcut"),
                            span = TileSpan.COMPACT,
                            shape = shape,
                            tone = runCatching { TileTone.valueOf(b.getString("tone")) }.getOrDefault(TileTone.SECONDARY),
                            customColumns = cols,
                            customHeightDp = heightDp,
                            customBgArgb = if (b.isNull("customBgArgb")) null else b.optInt("customBgArgb")
                        )
                        "FolderTile" -> {
                            val apps = parseAppKeyArray(b.optJSONArray("apps"))
                            val itemsArr = b.optJSONArray("items")
                            val items = if (itemsArr != null) {
                                (0 until itemsArr.length()).mapNotNull { j ->
                                    val itemObj = itemsArr.getJSONObject(j)
                                    when (itemObj.getString("type")) {
                                        "App" -> FolderItem.AppItem(
                                            id = itemObj.getString("id"),
                                            appKey = AppKey(itemObj.getString("packageName"), itemObj.getString("className"), itemObj.getLong("userSerial")),
                                            span = runCatching { TileSpan.valueOf(itemObj.getString("span")) }.getOrDefault(TileSpan.COMPACT),
                                            shape = runCatching { TileShapePreset.valueOf(itemObj.getString("shape")) }.getOrDefault(shape)
                                        )
                                        "Spacer" -> FolderItem.SpacerItem(
                                            id = itemObj.getString("id"),
                                            span = runCatching { TileSpan.valueOf(itemObj.getString("span")) }.getOrDefault(TileSpan.BANNER)
                                        )
                                        else -> null
                                    }
                                }
                            } else emptyList()

                            CanvasBlock.FolderTile(
                                id = id,
                                title = b.optString("title", "Folder"),
                                apps = apps,
                                span = TileSpan.COMPACT,
                                shape = shape,
                                tone = runCatching { TileTone.valueOf(b.getString("tone")) }.getOrDefault(TileTone.SURFACE),
                                customColumns = cols,
                                customHeightDp = heightDp,
                                layoutMode = runCatching { FolderLayoutMode.valueOf(b.getString("layoutMode")) }.getOrDefault(FolderLayoutMode.BENTO),
                                gridColumns = b.optInt("gridColumns", 4),
                                items = items
                            )
                        }
                        "SpacerBlock" -> CanvasBlock.SpacerBlock(
                            id = id,
                            span = TileSpan.COMPACT,
                            shape = shape,
                            customColumns = cols,
                            customHeightDp = heightDp
                        )
                        "WidgetBlock" -> CanvasBlock.WidgetBlock(
                            id = id,
                            appWidgetId = b.optInt("appWidgetId"),
                            heightTier = WidgetHeightTier.MEDIUM,
                            shape = shape,
                            customColumns = cols,
                            customHeightDp = heightDp
                        )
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
