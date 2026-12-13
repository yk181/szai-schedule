package cn.edu.szai.schedule.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import cn.edu.szai.schedule.R
import cn.edu.szai.schedule.model.AppSettings
import cn.edu.szai.schedule.model.ScheduleDateUtils
import cn.edu.szai.schedule.model.ScheduleTable
import cn.edu.szai.schedule.model.buildWeekGrid
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

object ScheduleImageExporter {

    private data class ExportColor(val accent: Int, val bg: Int, val title: Int, val sub: Int)

    private val lightColors = listOf(
        ExportColor(0xFF007AFF.toInt(), 0xFFE7F3FF.toInt(), 0xFF00408F.toInt(), 0xFF1A64B8.toInt()),
        ExportColor(0xFF28B44D.toInt(), 0xFFE6F8EB.toInt(), 0xFF125A26.toInt(), 0xFF247A3C.toInt()),
        ExportColor(0xFFFF9500.toInt(), 0xFFFFF2DF.toInt(), 0xFF7D4500.toInt(), 0xFFB36600.toInt()),
        ExportColor(0xFFAF52DE.toInt(), 0xFFF5E9FC.toInt(), 0xFF561D73.toInt(), 0xFF8135A8.toInt()),
        ExportColor(0xFFFF2D55.toInt(), 0xFFFFE8ED.toInt(), 0xFF870B25.toInt(), 0xFFC21E3E.toInt()),
        ExportColor(0xFF1AA7EC.toInt(), 0xFFE5F6FD.toInt(), 0xFF095175.toInt(), 0xFF1477A8.toInt()),
        ExportColor(0xFFD99B00.toInt(), 0xFFFEF7DE.toInt(), 0xFF6B4C00.toInt(), 0xFF996E00.toInt()),
        ExportColor(0xFF5856D6.toInt(), 0xFFECECFD.toInt(), 0xFF272578.toInt(), 0xFF4543B0.toInt()),
        ExportColor(0xFF00B8B0.toInt(), 0xFFE3F9F8.toInt(), 0xFF005753.toInt(), 0xFF00807A.toInt()),
        ExportColor(0xFFA2845E.toInt(), 0xFFF5EFE7.toInt(), 0xFF523F28.toInt(), 0xFF7A6141.toInt())
    )

    private val darkColors = listOf(
        ExportColor(0xFF0A84FF.toInt(), 0xFF132A45.toInt(), 0xFFD4EAFF.toInt(), 0xFF8CC4FF.toInt()),
        ExportColor(0xFF30D158.toInt(), 0xFF12301C.toInt(), 0xFFD5F9DF.toInt(), 0xFF86E59F.toInt()),
        ExportColor(0xFFFF9F0A.toInt(), 0xFF3B280D.toInt(), 0xFFFFE9C7.toInt(), 0xFFFFC978.toInt()),
        ExportColor(0xFFBF5AF2.toInt(), 0xFF2F173D.toInt(), 0xFFF2DCFF.toInt(), 0xFFDDA1FA.toInt()),
        ExportColor(0xFFFF375F.toInt(), 0xFF3D131D.toInt(), 0xFFFFD6DF.toInt(), 0xFFFF8AA1.toInt()),
        ExportColor(0xFF64D2FF.toInt(), 0xFF122F3D.toInt(), 0xFFD9F4FF.toInt(), 0xFF9BE4FF.toInt()),
        ExportColor(0xFFFFD60A.toInt(), 0xFF38300D.toInt(), 0xFFFFF5C2.toInt(), 0xFFFFE56B.toInt()),
        ExportColor(0xFF5E5CE6.toInt(), 0xFF1D1D42.toInt(), 0xFFE0E0FF.toInt(), 0xFFA7A6FF.toInt()),
        ExportColor(0xFF63E6E2.toInt(), 0xFF103332.toInt(), 0xFFD8FAF9.toInt(), 0xFF96EFEA.toInt()),
        ExportColor(0xFFAC8E68.toInt(), 0xFF2E261C.toInt(), 0xFFF2E6D8.toInt(), 0xFFD4BDA1.toInt())
    )

    /** Renders the given [week] timetable into a crisp 1080px-wide PNG and saves it to the phone Gallery. */
    fun exportWeekToGallery(
        context: Context,
        table: ScheduleTable,
        settings: AppSettings,
        week: Int,
        isDark: Boolean
    ): Result<String> {
        return try {
            val bitmap = renderWeekBitmap(context, table, settings, week, isDark)
            val fileName = "苏农课表_第${week}周_${System.currentTimeMillis() % 10000}.png"
            val savedLocation = saveBitmapToGallery(context, bitmap, fileName)
            bitmap.recycle()
            Result.success(savedLocation)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun renderWeekBitmap(
        context: Context,
        table: ScheduleTable,
        settings: AppSettings,
        week: Int,
        isDark: Boolean
    ): Bitmap {
        val width = 1080
        val sections = settings.dailySections.coerceIn(8, 12)
        val dayCount = if (settings.showWeekend) 7 else 5

        val headerH = 178
        val dayBarH = 104
        val rowH = 132
        val footerH = 74
        val height = headerH + dayBarH + sections * rowH + footerH
        val railW = 96f
        val colW = (width - railW) / dayCount

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgColor = if (isDark) 0xFF000000.toInt() else 0xFFF2F2F7.toInt()
        val surfaceColor = if (isDark) 0xFF1C1C1E.toInt() else 0xFFFFFFFF.toInt()
        val labelColor = if (isDark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        val secondaryColor = if (isDark) 0xFF98989F.toInt() else 0xFF6E6E73.toInt()
        val gridColor = if (isDark) 0xFF2C2C2E.toInt() else 0xFFE5E5EA.toInt()
        val redColor = if (isDark) 0xFFFF453A.toInt() else 0xFFFF3B30.toInt()

        canvas.drawColor(bgColor)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        // 1. Header Card Area
        fillPaint.color = surfaceColor
        canvas.drawRect(0f, 0f, width.toFloat(), (headerH + dayBarH).toFloat(), fillPaint)

        // Official SZAI Emblem in Header
        val emblem = try {
            BitmapFactory.decodeResource(context.resources, R.drawable.ic_szai_emblem)
        } catch (_: Exception) { null }
        if (emblem != null) {
            val dest = Rect(42, 40, 140, 138)
            canvas.drawBitmap(emblem, null, dest, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            emblem.recycle()
        }

        val monday = ScheduleDateUtils.dateForWeekAndDay(table.semesterStartDate, week, 1)
        val monthNum = monday.get(Calendar.MONTH) + 1
        val yearNum = monday.get(Calendar.YEAR)

        textPaint.color = labelColor
        textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textPaint.textSize = 52f
        canvas.drawText("第 $week 周课表", 162f, 92f, textPaint)

        textPaint.color = secondaryColor
        textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textPaint.textSize = 28f
        canvas.drawText("${yearNum}年${monthNum}月 · ${settings.schoolName} · ${table.name}", 162f, 136f, textPaint)

        // 2. Weekday Strip
        val todayCal = Calendar.getInstance()
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = secondaryColor
        textPaint.textSize = 25f
        textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("${monthNum}月", railW / 2f, headerH + 62f, textPaint)

        for (day in 1..dayCount) {
            val dCal = ScheduleDateUtils.dateForWeekAndDay(table.semesterStartDate, week, day)
            val isToday = ScheduleDateUtils.isSameDay(dCal, todayCal)
            val cx = railW + (day - 0.5f) * colW

            textPaint.color = if (isToday) redColor else secondaryColor
            textPaint.textSize = 24f
            textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(ScheduleDateUtils.dayOfWeekShortLabel(day), cx, headerH + 34f, textPaint)

            if (isToday) {
                fillPaint.color = redColor
                canvas.drawCircle(cx, headerH + 68f, 24f, fillPaint)
            }
            textPaint.color = if (isToday) Color.WHITE else labelColor
            textPaint.textSize = 28f
            textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText("${dCal.get(Calendar.DAY_OF_MONTH)}", cx, headerH + 78f, textPaint)
        }

        // Divider below header
        fillPaint.color = gridColor
        val gridTop = (headerH + dayBarH).toFloat()
        canvas.drawRect(0f, gridTop, width.toFloat(), gridTop + 2f, fillPaint)

        // 3. Left Time Rail & Subtle Grid Lines
        fillPaint.color = if (isDark) 0xFF141416.toInt() else 0xFFF9F9FB.toInt()
        canvas.drawRect(0f, gridTop, railW, gridTop + sections * rowH, fillPaint)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gridColor
            strokeWidth = 1.5f
        }
        for (sec in 1..sections) {
            val top = gridTop + (sec - 1) * rowH
            val cy = top + rowH / 2f
            val period = settings.periodTimes.firstOrNull { it.section == sec }

            textPaint.textAlign = Paint.Align.CENTER
            textPaint.color = labelColor
            textPaint.textSize = 28f
            textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText("$sec", railW / 2f, cy - 10f, textPaint)

            if (period != null) {
                textPaint.color = secondaryColor
                textPaint.textSize = 20f
                textPaint.typeface = Typeface.DEFAULT
                canvas.drawText(period.startTime, railW / 2f, cy + 20f, textPaint)
                canvas.drawText(period.endTime, railW / 2f, cy + 44f, textPaint)
            }

            linePaint.strokeWidth = if (sec == 4 || sec == 8) 3f else 1.5f
            canvas.drawLine(0f, top + rowH, width.toFloat(), top + rowH, linePaint)
        }

        linePaint.strokeWidth = 1.5f
        for (day in 1 until dayCount) {
            val x = railW + day * colW
            canvas.drawLine(x, gridTop, x, gridTop + sections * rowH, linePaint)
        }

        // 4. Apple Calendar Course Cards
        val paletteList = if (isDark) darkColors else lightColors
        for (slot in buildWeekGrid(table.courses, week, dayCount, sections)) {
            val course = slot.courses.first()
            val startClamped = slot.startSection
            val endClamped = slot.endSection
            val left = railW + (course.dayOfWeek - 1) * colW + 5f
            val top = gridTop + (startClamped - 1) * rowH + 5f
            val right = railW + course.dayOfWeek * colW - 5f
            val bottom = gridTop + endClamped * rowH - 5f
            val pal = paletteList[course.colorIndex.mod(paletteList.size)]

            val cardRect = RectF(left, top, right, bottom)
            fillPaint.color = pal.bg
            canvas.drawRoundRect(cardRect, 18f, 18f, fillPaint)

            // Left Apple accent bar
            fillPaint.color = pal.accent
            val barRect = RectF(left + 7f, top + 10f, left + 15f, bottom - 10f)
            canvas.drawRoundRect(barRect, 4f, 4f, fillPaint)

            // Course title & location via StaticLayout
            val textWidth = (right - left - 28f).toInt().coerceAtLeast(24)
            val bodySb = if (slot.courses.size > 1) {
                StringBuilder("${slot.courses.size} 门重叠\n").append(
                    slot.courses.joinToString("\n") { "${it.startSection}-${it.endSection} ${it.name}" }
                )
            } else {
                StringBuilder(course.name).apply {
                    if (course.location.isNotBlank()) append("\n@").append(course.location)
                    if (course.spanCount() >= 2 && course.teacher.isNotBlank()) append("\n").append(course.teacher)
                }
            }

            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pal.title
                textSize = if (dayCount <= 5) 26f else 22f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val layout = StaticLayout.Builder.obtain(bodySb.toString(), 0, bodySb.length, tp, textWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(4f, 1.0f)
                .setMaxLines(3 * (endClamped - startClamped + 1))
                .build()

            canvas.save()
            canvas.clipRect(left + 20f, top + 8f, right - 6f, bottom - 8f)
            canvas.translate(left + 22f, top + 12f)
            layout.draw(canvas)
            canvas.restore()
        }

        // 5. Clean Footer
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = secondaryColor
        textPaint.textSize = 24f
        textPaint.typeface = Typeface.DEFAULT
        canvas.drawText("苏农课表 · ${settings.schoolName}", width / 2f, height - 28f, textPaint)

        return bitmap
    }

    private fun saveBitmapToGallery(context: Context, bitmap: Bitmap, fileName: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/苏农课表")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法创建系统相册图片记录")
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return "相册/苏农课表/$fileName"
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "苏农课表").apply { mkdirs() }
            val file = File(dir, fileName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            return file.absolutePath
        }
    }
}
