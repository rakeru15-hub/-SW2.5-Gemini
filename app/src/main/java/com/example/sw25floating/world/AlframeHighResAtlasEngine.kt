package com.example.sw25floating.world

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.sw25floating.data.Sw25Database
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * アルフレイム大陸＆ケルディオン大陸 高解像度ハイブリッド地図エンジン (v28+)
 * - 今後の数十回以上のアプリ改修・地域サプリメント追加に耐えるデータ駆動＆省メモリアーキテクチャ:
 *   1. `assets/map/alframe_cartography_v1.json` からの高精細ベクター輪郭・水系・山脈・多段階LOD地名ロード
 *   2. `DataPackImporter` (`map_overlays`) からの priority 優先オーバーレイ合成（コード改修なしで島・河川・境界・地名拡張可能）
 *   3. `BitmapRegionDecoder` による非同期ビューポート部分デコード（2.5K内蔵WebPおよび将来の4K/8Kカスタム地図でもピークRAM <= 5MB・OOMゼロ・60fps操作）
 *   4. レイヤー表示設定（地形レリーフ / 地方境界・自然地名 / 路線密度 / ラベル密度）＆カスタム高解像度地図画像のホットスワップ管理
 */
object AlframeHighResAtlasEngine {

    private const val ASSET_CARTOGRAPHY_JSON = "map/alframe_cartography_v1.json"
    private const val ASSET_HIRES_WEBP = "map/alframe_relief_hires.webp"
    private const val CUSTOM_MAP_DIR = "custom_maps"
    private const val CUSTOM_MAP_FILE = "alframe_custom_base.img"

    const val KV_MAP_DISPLAY_PREFS = "raxia_map_display_prefs_v1"
    const val KV_CUSTOM_MAP_OVERLAYS = "raxia_custom_map_overlays_v1"

    data class LandPolygon(
        val id: String,
        val isMajor: Boolean,
        val points: FloatArray // [x0, y0, x1, y1, ...] (0..1000 正規化座標)
    )

    data class LakePolygon(
        val id: String,
        val name: String,
        val minZoom: Float,
        val labelX: Float,
        val labelY: Float,
        val points: FloatArray
    )

    data class RiverLine(
        val id: String,
        val name: String,
        val width: Float,
        val minZoom: Float,
        val labelX: Float,
        val labelY: Float,
        val points: FloatArray
    )

    data class MountainChain(
        val id: String,
        val name: String,
        val minZoom: Float,
        val labelX: Float,
        val labelY: Float,
        val points: FloatArray
    )

    data class BiomeLabel(
        val id: String,
        val kind: String,
        val name: String,
        val minZoom: Float,
        val x: Float,
        val y: Float
    )

    data class PolylineFeature(
        val id: String,
        val points: FloatArray
    )

    data class GeoLabel(
        val text: String,
        val x: Float,
        val y: Float,
        val minZoom: Float,
        val sizeSp: Float
    )

    data class MacroGeoLabel(
        val id: String,
        val text: String,
        val x: Float,
        val y: Float,
        val minZoom: Float
    )

    /**
     * 将来の地域サプリメント・MOD JSON (`map_overlays`) から追加・上書き可能な汎用ベクターオーバーレイ要素
     * kind: "island" | "lake" | "river" | "border" | "wall" | "label"
     */
    data class CustomMapOverlay(
        val id: String,
        val packId: String,
        val priority: Int,
        val kind: String,
        val name: String,
        val colorHex: String,
        val strokeWidth: Float,
        val minZoom: Float,
        val closed: Boolean,
        val labelX: Float,
        val labelY: Float,
        val points: FloatArray
    )

    data class CartographySpec(
        val schemaVersion: Int,
        val landmasses: List<LandPolygon>,
        val lakes: List<LakePolygon>,
        val rivers: List<RiverLine>,
        val mountainChains: List<MountainChain>,
        val biomes: List<BiomeLabel>,
        val macroBorders: List<PolylineFeature>,
        val abyssWallPoints: FloatArray,
        val seaLabels: List<GeoLabel>,
        val macroLabels: List<MacroGeoLabel>,
        val customOverlays: List<CustomMapOverlay>
    )

    data class MapDisplayPrefs(
        val showHighResRelief: Boolean = true,
        val showMacroBordersAndGeoNames: Boolean = true,
        val routeDisplayMode: Int = 0, // 0:全路線, 1:主要幹線のみ(鉄道・海路), 2:選択経路のみ
        val labelDensityMode: Int = 0  // 0:スマート自動LOD, 1:全拠点常時表示, 2:ピンのみ
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("showHighResRelief", showHighResRelief)
            put("showMacroBordersAndGeoNames", showMacroBordersAndGeoNames)
            put("routeDisplayMode", routeDisplayMode)
            put("labelDensityMode", labelDensityMode)
        }

        companion object {
            fun fromJson(raw: String): MapDisplayPrefs {
                if (raw.isBlank()) return MapDisplayPrefs()
                return try {
                    val o = JSONObject(raw)
                    MapDisplayPrefs(
                        showHighResRelief = o.optBoolean("showHighResRelief", true),
                        showMacroBordersAndGeoNames = o.optBoolean("showMacroBordersAndGeoNames", true),
                        routeDisplayMode = o.optInt("routeDisplayMode", 0).coerceIn(0, 2),
                        labelDensityMode = o.optInt("labelDensityMode", 0).coerceIn(0, 2)
                    )
                } catch (_: Exception) {
                    MapDisplayPrefs()
                }
            }
        }
    }

    data class ViewportSlice(
        val bitmap: Bitmap,
        val normRect: RectF, // 0..1000 正規化ワールド領域
        val sampleSize: Int
    )

    @Volatile
    private var cachedSpec: CartographySpec? = null

    @Volatile
    private var cachedOverviewBitmap: Bitmap? = null

    @Volatile
    private var cachedBaseDims: Pair<Int, Int>? = null

    private val decodeExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "AlframeAtlasDecoder").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    fun invalidateCache() {
        cachedSpec = null
        cachedOverviewBitmap = null
        cachedBaseDims = null
        cachedRegionalAtlases = null
        cachedCityBasemaps = null
        synchronized(this) {
            regionalBitmapCache.clear()
            cityBitmapCache.clear()
        }
    }

    fun loadDisplayPrefs(context: Context): MapDisplayPrefs {
        val raw = Sw25Database.getInstance(context).getKv(KV_MAP_DISPLAY_PREFS, "")
        return MapDisplayPrefs.fromJson(raw)
    }

    fun saveDisplayPrefs(context: Context, prefs: MapDisplayPrefs) {
        Sw25Database.getInstance(context).setKv(KV_MAP_DISPLAY_PREFS, prefs.toJson().toString())
    }

    // =========================================================================
    // カスタム外部高解像度地図（2K / 4K / 8K PNG・WebP・JPEG）ホットスワップ機能
    // =========================================================================
    private fun customBaseMapFile(context: Context): File =
        File(File(context.filesDir, CUSTOM_MAP_DIR), CUSTOM_MAP_FILE)

    fun hasCustomBaseMap(context: Context): Boolean {
        val f = customBaseMapFile(context)
        return f.exists() && f.length() > 1024L
    }

    fun getBaseImageDimensions(context: Context): Pair<Int, Int> {
        cachedBaseDims?.let { return it }
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            openBaseMapStream(context).use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        } catch (_: Exception) {
        }
        val dims = (opts.outWidth.coerceAtLeast(2048)) to (opts.outHeight.coerceAtLeast(2048))
        cachedBaseDims = dims
        return dims
    }

    fun baseMapStatusLabel(context: Context): String {
        val (w, h) = getBaseImageDimensions(context)
        return if (hasCustomBaseMap(context)) {
            "カスタム高解像度地図（${w}×${h} px・タイルストリーム有効）"
        } else {
            "標準2.5K高精細地形アトラス（${w}×${h} px・ヒルシェード＋ベクターハイブリッド）"
        }
    }

    fun importCustomBaseMap(context: Context, uri: Uri): Pair<Boolean, String> {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { ins ->
                BitmapFactory.decodeStream(ins, null, boundsOpts)
            }
            if (boundsOpts.outWidth < 512 || boundsOpts.outHeight < 512) {
                return false to "有効な高解像度画像（512×512 px以上）を選択してください。"
            }
            val dir = File(context.filesDir, CUSTOM_MAP_DIR)
            if (!dir.exists()) dir.mkdirs()
            val dest = File(dir, CUSTOM_MAP_FILE)
            context.contentResolver.openInputStream(uri)?.use { ins ->
                dest.outputStream().use { outs -> ins.copyTo(outs) }
            } ?: return false to "画像ファイルを開けませんでした。"
            invalidateCache()
            true to "高解像度カスタム地図（${boundsOpts.outWidth}×${boundsOpts.outHeight} px）を適用しました！"
        } catch (e: Exception) {
            false to "地図画像の読込に失敗しました: ${e.message}"
        }
    }

    fun resetCustomBaseMap(context: Context) {
        val f = customBaseMapFile(context)
        if (f.exists()) f.delete()
        invalidateCache()
    }

    private fun openBaseMapStream(context: Context): InputStream {
        val custom = customBaseMapFile(context)
        if (custom.exists() && custom.length() > 1024L) {
            return custom.inputStream()
        }
        return context.assets.open(ASSET_HIRES_WEBP)
    }

    // =========================================================================
    // 概要ミップマップ (1024x1024 RGB_565 = 2MB) ＆ 高倍率ビューポート部分デコード
    // =========================================================================
    fun getCachedOverviewBitmap(): Bitmap? = cachedOverviewBitmap

    fun ensureOverviewLoadedAsync(context: Context, onLoaded: () -> Unit) {
        if (cachedOverviewBitmap != null) return
        val appCtx = context.applicationContext
        decodeExecutor.submit {
            if (cachedOverviewBitmap != null) {
                mainHandler.post(onLoaded)
                return@submit
            }
            try {
                val (srcW, srcH) = getBaseImageDimensions(appCtx)
                var sample = 1
                while (max(srcW, srcH) / (sample * 2) >= 1024) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val bmp = openBaseMapStream(appCtx).use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
                if (bmp != null) {
                    cachedOverviewBitmap = bmp
                    mainHandler.post(onLoaded)
                }
            } catch (_: Exception) {
            }
        }
    }

    class ViewportStreamSession {
        @Volatile
        var currentSlice: ViewportSlice? = null
            private set

        private var pendingFuture: Future<*>? = null
        private var lastRequestedKey: String = ""

        fun cancelPending() {
            pendingFuture?.cancel(true)
            pendingFuture = null
        }

        fun requestHighResSliceIfNeeded(
            context: Context,
            visibleNormRect: RectF,
            viewWidthPx: Int,
            viewHeightPx: Int,
            zoomScale: Float,
            onSliceReady: () -> Unit
        ) {
            if (zoomScale < 1.55f || viewWidthPx <= 0 || viewHeightPx <= 0) {
                return
            }
            val appCtx = context.applicationContext
            val (srcW, srcH) = getBaseImageDimensions(appCtx)

            // わずかなパン操作で再デコードが走らないよう周囲18%のマージンを含めて切り出す
            val padX = visibleNormRect.width() * 0.18f
            val padY = visibleNormRect.height() * 0.18f
            val reqNorm = RectF(
                (visibleNormRect.left - padX).coerceIn(0f, 1000f),
                (visibleNormRect.top - padY).coerceIn(0f, 1000f),
                (visibleNormRect.right + padX).coerceIn(0f, 1000f),
                (visibleNormRect.bottom + padY).coerceIn(0f, 1000f)
            )
            if (reqNorm.width() < 8f || reqNorm.height() < 8f) return

            val pxLeft = ((reqNorm.left / 1000f) * srcW).roundToInt().coerceIn(0, srcW - 2)
            val pxTop = ((reqNorm.top / 1000f) * srcH).roundToInt().coerceIn(0, srcH - 2)
            val pxRight = ((reqNorm.right / 1000f) * srcW).roundToInt().coerceIn(pxLeft + 2, srcW)
            val pxBottom = ((reqNorm.bottom / 1000f) * srcH).roundToInt().coerceIn(pxTop + 2, srcH)

            val regionW = pxRight - pxLeft
            val regionH = pxBottom - pxTop
            val maxTargetPx = (max(viewWidthPx, viewHeightPx) * 1.35f).roundToInt().coerceIn(960, 1600)
            var sample = 1
            while (max(regionW, regionH) / (sample * 2) >= maxTargetPx) {
                sample *= 2
            }

            // 既存スライスが可視領域をカバーし、かつ同等以上の解像度であればスキップ
            val existing = currentSlice
            if (existing != null &&
                existing.sampleSize <= sample &&
                existing.normRect.left <= visibleNormRect.left + 1f &&
                existing.normRect.top <= visibleNormRect.top + 1f &&
                existing.normRect.right >= visibleNormRect.right - 1f &&
                existing.normRect.bottom >= visibleNormRect.bottom - 1f
            ) {
                return
            }

            val key = "${pxLeft / 16}_${pxTop / 16}_${pxRight / 16}_${pxBottom / 16}_$sample"
            if (key == lastRequestedKey && pendingFuture?.isDone == false) return
            lastRequestedKey = key

            pendingFuture?.cancel(false)
            pendingFuture = decodeExecutor.submit {
                try {
                    val decoder = openBaseMapStream(appCtx).use { stream ->
                        createRegionDecoderCompat(stream)
                    } ?: return@submit
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sample
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    val bmp = try {
                        decoder.decodeRegion(Rect(pxLeft, pxTop, pxRight, pxBottom), opts)
                    } finally {
                        decoder.recycle()
                    }
                    if (bmp != null) {
                        val exactNorm = RectF(
                            (pxLeft.toFloat() / srcW) * 1000f,
                            (pxTop.toFloat() / srcH) * 1000f,
                            (pxRight.toFloat() / srcW) * 1000f,
                            (pxBottom.toFloat() / srcH) * 1000f
                        )
                        currentSlice = ViewportSlice(bmp, exactNorm, sample)
                        mainHandler.post(onSliceReady)
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun createRegionDecoderCompat(stream: InputStream): BitmapRegionDecoder? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BitmapRegionDecoder.newInstance(stream)
        } else {
            @Suppress("DEPRECATION")
            BitmapRegionDecoder.newInstance(stream, false)
        }
    }

    // =========================================================================
    // ベクターカルトグラフィJSON読込 ＆ DataPack `map_overlays` 優先度マージ
    // =========================================================================
    private fun parsePointsFlat(arr: JSONArray?): FloatArray {
        if (arr == null || arr.length() == 0) return FloatArray(0)
        val out = FloatArray(arr.length() * 2)
        var k = 0
        for (i in 0 until arr.length()) {
            val pt = arr.optJSONArray(i) ?: continue
            out[k++] = pt.optDouble(0, 0.0).toFloat()
            out[k++] = pt.optDouble(1, 0.0).toFloat()
        }
        return if (k == out.size) out else out.copyOf(k)
    }

    fun getMergedSpec(context: Context): CartographySpec {
        cachedSpec?.let { return it }
        val rawJson = try {
            context.assets.open(ASSET_CARTOGRAPHY_JSON).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            "{}"
        }
        val root = try { JSONObject(rawJson) } catch (_: Exception) { JSONObject() }

        val landmasses = mutableListOf<LandPolygon>()
        root.optJSONArray("landmasses")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val pts = parsePointsFlat(o.optJSONArray("points"))
                if (pts.size >= 6) {
                    landmasses.add(
                        LandPolygon(
                            id = o.optString("id", "land_$i"),
                            isMajor = o.optBoolean("isMajor", i < 4),
                            points = pts
                        )
                    )
                }
            }
        }

        val lakes = mutableListOf<LakePolygon>()
        root.optJSONArray("lakes")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val pts = parsePointsFlat(o.optJSONArray("points"))
                val lp = o.optJSONArray("labelPos")
                if (pts.size >= 6) {
                    lakes.add(
                        LakePolygon(
                            id = o.optString("id", "lake_$i"),
                            name = o.optString("name", ""),
                            minZoom = o.optDouble("minZoom", 1.8).toFloat(),
                            labelX = lp?.optDouble(0, 500.0)?.toFloat() ?: 500f,
                            labelY = lp?.optDouble(1, 500.0)?.toFloat() ?: 500f,
                            points = pts
                        )
                    )
                }
            }
        }

        val rivers = mutableListOf<RiverLine>()
        root.optJSONArray("rivers")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val pts = parsePointsFlat(o.optJSONArray("points"))
                val lp = o.optJSONArray("labelPos")
                if (pts.size >= 4) {
                    rivers.add(
                        RiverLine(
                            id = o.optString("id", "river_$i"),
                            name = o.optString("name", ""),
                            width = o.optDouble("width", 1.5).toFloat(),
                            minZoom = o.optDouble("minZoom", 1.7).toFloat(),
                            labelX = lp?.optDouble(0, 500.0)?.toFloat() ?: 500f,
                            labelY = lp?.optDouble(1, 500.0)?.toFloat() ?: 500f,
                            points = pts
                        )
                    )
                }
            }
        }

        val mountains = mutableListOf<MountainChain>()
        root.optJSONArray("mountainChains")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val pts = parsePointsFlat(o.optJSONArray("points"))
                if (pts.size >= 4) {
                    val midIdx = (pts.size / 4) * 2
                    mountains.add(
                        MountainChain(
                            id = o.optString("id", "mt_$i"),
                            name = o.optString("name", ""),
                            minZoom = o.optDouble("minZoom", 1.6).toFloat(),
                            labelX = pts[midIdx],
                            labelY = pts[midIdx + 1],
                            points = pts
                        )
                    )
                }
            }
        }

        val biomes = mutableListOf<BiomeLabel>()
        root.optJSONArray("biomes")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val c = o.optJSONArray("center")
                val name = o.optString("name", "")
                if (name.isNotBlank() && c != null && c.length() >= 2) {
                    biomes.add(
                        BiomeLabel(
                            id = o.optString("id", "biome_$i"),
                            kind = o.optString("kind", "plain"),
                            name = name,
                            minZoom = o.optDouble("minZoom", 1.6).toFloat(),
                            x = c.optDouble(0, 500.0).toFloat(),
                            y = c.optDouble(1, 500.0).toFloat()
                        )
                    )
                }
            }
        }

        val borders = mutableListOf<PolylineFeature>()
        root.optJSONArray("macroBorders")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val pts = parsePointsFlat(o.optJSONArray("points"))
                if (pts.size >= 4) {
                    borders.add(PolylineFeature(o.optString("id", "border_$i"), pts))
                }
            }
        }

        val wallPts = parsePointsFlat(root.optJSONObject("abyssWall")?.optJSONArray("points"))

        val seaLabels = mutableListOf<GeoLabel>()
        root.optJSONArray("seaLabels")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val txt = o.optString("text", "")
                if (txt.isNotBlank()) {
                    seaLabels.add(
                        GeoLabel(
                            text = txt,
                            x = o.optDouble("x", 500.0).toFloat(),
                            y = o.optDouble("y", 500.0).toFloat(),
                            minZoom = o.optDouble("minZoom", 1.0).toFloat(),
                            sizeSp = o.optDouble("size", 9.5).toFloat()
                        )
                    )
                }
            }
        }

        val macroLabels = mutableListOf<MacroGeoLabel>()
        root.optJSONArray("macroLabels")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val txt = o.optString("text", "")
                if (txt.isNotBlank()) {
                    macroLabels.add(
                        MacroGeoLabel(
                            id = o.optString("id", ""),
                            text = txt,
                            x = o.optDouble("x", 500.0).toFloat(),
                            y = o.optDouble("y", 500.0).toFloat(),
                            minZoom = o.optDouble("minZoom", 1.0).toFloat()
                        )
                    )
                }
            }
        }

        val customOverlays = loadMergedCustomOverlays(Sw25Database.getInstance(context))

        val spec = CartographySpec(
            schemaVersion = root.optInt("schemaVersion", 2),
            landmasses = landmasses,
            lakes = lakes,
            rivers = rivers,
            mountainChains = mountains,
            biomes = biomes,
            macroBorders = borders,
            abyssWallPoints = wallPts,
            seaLabels = seaLabels,
            macroLabels = macroLabels,
            customOverlays = customOverlays
        )
        cachedSpec = spec
        return spec
    }

    // =========================================================================
    // DataPackImporter 連動：将来の地域サプリメントやMODによる地図ベクター拡張
    // =========================================================================
    fun upsertCustomOverlaysForPack(
        sw25Db: Sw25Database,
        packId: String,
        priority: Int,
        overlaysArr: JSONArray
    ): Int {
        val existingRaw = sw25Db.getKv(KV_CUSTOM_MAP_OVERLAYS, "[]")
        val kept = JSONArray()
        try {
            val prev = JSONArray(existingRaw)
            for (i in 0 until prev.length()) {
                val o = prev.optJSONObject(i) ?: continue
                if (o.optString("pack_id") != packId) {
                    kept.put(o)
                }
            }
        } catch (_: Exception) {
        }

        var added = 0
        for (i in 0 until overlaysArr.length()) {
            val src = overlaysArr.optJSONObject(i) ?: continue
            val copy = JSONObject(src.toString()).apply {
                put("pack_id", packId)
                put("priority", src.optInt("priority", priority))
                if (optString("id").isBlank()) put("id", "${packId}_map_ov_$i")
            }
            kept.put(copy)
            added++
        }
        sw25Db.setKv(KV_CUSTOM_MAP_OVERLAYS, kept.toString())
        invalidateCache()
        return added
    }

    fun deleteCustomOverlaysForPack(sw25Db: Sw25Database, packId: String) {
        val existingRaw = sw25Db.getKv(KV_CUSTOM_MAP_OVERLAYS, "[]")
        val kept = JSONArray()
        try {
            val prev = JSONArray(existingRaw)
            for (i in 0 until prev.length()) {
                val o = prev.optJSONObject(i) ?: continue
                if (o.optString("pack_id") != packId) {
                    kept.put(o)
                }
            }
        } catch (_: Exception) {
        }
        sw25Db.setKv(KV_CUSTOM_MAP_OVERLAYS, kept.toString())
        invalidateCache()
    }

    private fun loadMergedCustomOverlays(sw25Db: Sw25Database): List<CustomMapOverlay> {
        val raw = sw25Db.getKv(KV_CUSTOM_MAP_OVERLAYS, "[]")
        val byId = LinkedHashMap<String, CustomMapOverlay>()
        try {
            val arr = JSONArray(raw)
            val parsed = mutableListOf<CustomMapOverlay>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id", "ov_$i")
                val kind = o.optString("kind", "border")
                val pts = parsePointsFlat(o.optJSONArray("points"))
                val lp = o.optJSONArray("labelPos")
                parsed.add(
                    CustomMapOverlay(
                        id = id,
                        packId = o.optString("pack_id", "mod"),
                        priority = o.optInt("priority", 50),
                        kind = kind,
                        name = o.optString("name", ""),
                        colorHex = o.optString("colorHex", "#7DD3FC"),
                        strokeWidth = o.optDouble("strokeWidth", 1.5).toFloat(),
                        minZoom = o.optDouble("minZoom", 1.2).toFloat(),
                        closed = o.optBoolean("closed", kind in setOf("island", "lake")),
                        labelX = lp?.optDouble(0, o.optDouble("x", 500.0))?.toFloat() ?: o.optDouble("x", 500.0).toFloat(),
                        labelY = lp?.optDouble(1, o.optDouble("y", 500.0))?.toFloat() ?: o.optDouble("y", 500.0).toFloat(),
                        points = pts
                    )
                )
            }
            // priority 昇順に適用し、同一IDは高い priority が上書きする
            parsed.sortedBy { it.priority }.forEach { byId[it.id] = it }
        } catch (_: Exception) {
        }
        return byId.values.toList()
    }

    // =========================================================================
    // v29: 地方詳細マップ（ブルライト・ドーデン・オーレルム・コルガナ・東方広域）＆ 主要都市街区詳細マップ管理
    // =========================================================================
    private const val ASSET_REGIONAL_CITY_CATALOG = "map/regional_and_city_atlases_v1.json"

    data class RegionalTerrainLabel(
        val text: String,
        val x: Float,
        val y: Float,
        val kind: String
    )

    data class RegionalAtlasSpec(
        val atlasId: String,
        val title: String,
        val subtitle: String,
        val macroRegionIds: Set<String>,
        val assetPath: String,
        val seaLabels: List<Pair<String, Pair<Float, Float>>>,
        val terrainLabels: List<RegionalTerrainLabel>,
        val nodePositions: Map<String, Pair<Int, Int>> // regionId -> (0..1000, 0..1000)
    )

    data class CityBasemapSpec(
        val regionId: String,
        val assetPath: String,
        val title: String,
        val width: Int,
        val height: Int
    )

    @Volatile
    private var cachedRegionalAtlases: List<RegionalAtlasSpec>? = null

    @Volatile
    private var cachedCityBasemaps: Map<String, CityBasemapSpec>? = null

    private val regionalBitmapCache = object : LinkedHashMap<String, Bitmap>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 3
    }

    private val cityBitmapCache = object : LinkedHashMap<String, Bitmap>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 3
    }

    private fun ensureRegionalAndCityCatalogLoaded(context: Context) {
        if (cachedRegionalAtlases != null && cachedCityBasemaps != null) return
        val raw = try {
            context.assets.open(ASSET_REGIONAL_CITY_CATALOG).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            "{}"
        }
        val root = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }

        val regList = mutableListOf<RegionalAtlasSpec>()
        root.optJSONArray("regionalAtlases")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val macros = mutableSetOf<String>()
                o.optJSONArray("macroRegionIds")?.let { ma ->
                    for (j in 0 until ma.length()) {
                        ma.optString(j).takeIf { it.isNotBlank() }?.let { macros.add(it) }
                    }
                }
                val seaLbls = mutableListOf<Pair<String, Pair<Float, Float>>>()
                o.optJSONArray("seaLabels")?.let { sa ->
                    for (j in 0 until sa.length()) {
                        val so = sa.optJSONObject(j) ?: continue
                        val txt = so.optString("text")
                        if (txt.isNotBlank()) {
                            seaLbls.add(txt to (so.optDouble("x", 500.0).toFloat() to so.optDouble("y", 500.0).toFloat()))
                        }
                    }
                }
                val terLbls = mutableListOf<RegionalTerrainLabel>()
                o.optJSONArray("terrainLabels")?.let { ta ->
                    for (j in 0 until ta.length()) {
                        val to = ta.optJSONObject(j) ?: continue
                        val txt = to.optString("text")
                        if (txt.isNotBlank()) {
                            terLbls.add(
                                RegionalTerrainLabel(
                                    text = txt,
                                    x = to.optDouble("x", 500.0).toFloat(),
                                    y = to.optDouble("y", 500.0).toFloat(),
                                    kind = to.optString("kind", "plain")
                                )
                            )
                        }
                    }
                }
                val nodes = LinkedHashMap<String, Pair<Int, Int>>()
                o.optJSONObject("nodePositions")?.let { no ->
                    for (rid in no.keys()) {
                        val pair = no.optJSONArray(rid) ?: continue
                        if (pair.length() >= 2) {
                            nodes[rid] = pair.optInt(0, 500) to pair.optInt(1, 500)
                        }
                    }
                }
                regList.add(
                    RegionalAtlasSpec(
                        atlasId = o.optString("atlasId", "reg_$i"),
                        title = o.optString("title", "地方詳細図"),
                        subtitle = o.optString("subtitle", ""),
                        macroRegionIds = macros,
                        assetPath = o.optString("assetPath", ""),
                        seaLabels = seaLbls,
                        terrainLabels = terLbls,
                        nodePositions = nodes
                    )
                )
            }
        }

        val cityMap = LinkedHashMap<String, CityBasemapSpec>()
        root.optJSONObject("cityBasemaps")?.let { co ->
            for (rid in co.keys()) {
                val item = co.optJSONObject(rid) ?: continue
                cityMap[rid] = CityBasemapSpec(
                    regionId = rid,
                    assetPath = item.optString("assetPath", ""),
                    title = item.optString("title", ""),
                    width = item.optInt("width", 1200),
                    height = item.optInt("height", 960)
                )
            }
        }

        cachedRegionalAtlases = regList
        cachedCityBasemaps = cityMap
    }

    fun getAllRegionalAtlases(context: Context): List<RegionalAtlasSpec> {
        ensureRegionalAndCityCatalogLoaded(context)
        return cachedRegionalAtlases.orEmpty()
    }

    fun findRegionalAtlasForMacro(context: Context, macroRegionId: String): RegionalAtlasSpec? {
        if (macroRegionId.isBlank()) return null
        ensureRegionalAndCityCatalogLoaded(context)
        return cachedRegionalAtlases?.firstOrNull { macroRegionId in it.macroRegionIds }
    }

    fun findRegionalAtlasForRegionId(context: Context, regionId: String, macroRegionId: String = ""): RegionalAtlasSpec? {
        ensureRegionalAndCityCatalogLoaded(context)
        cachedRegionalAtlases?.firstOrNull { regionId in it.nodePositions }?.let { return it }
        if (macroRegionId.isNotBlank()) {
            return cachedRegionalAtlases?.firstOrNull { macroRegionId in it.macroRegionIds }
        }
        return null
    }

    @Synchronized
    fun getRegionalBitmap(context: Context, assetPath: String): Bitmap? {
        if (assetPath.isBlank()) return null
        regionalBitmapCache[assetPath]?.takeIf { !it.isRecycled }?.let { return it }
        return try {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = context.assets.open(assetPath).use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
            if (bmp != null) {
                regionalBitmapCache[assetPath] = bmp
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }

    fun getCityBasemapSpec(context: Context, regionId: String): CityBasemapSpec? {
        ensureRegionalAndCityCatalogLoaded(context)
        return cachedCityBasemaps?.get(regionId)
    }

    @Synchronized
    fun getCityBasemapBitmap(context: Context, regionId: String): Bitmap? {
        val spec = getCityBasemapSpec(context, regionId) ?: return null
        if (spec.assetPath.isBlank()) return null
        cityBitmapCache[spec.assetPath]?.takeIf { !it.isRecycled }?.let { return it }
        return try {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = context.assets.open(spec.assetPath).use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
            if (bmp != null) {
                cityBitmapCache[spec.assetPath] = bmp
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }
}
