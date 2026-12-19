package com.example.gridsurge.game.share

import android.content.Context
import android.content.Intent
import android.graphics.*
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

object CyberShareCardGenerator {

    fun generateAndShareClashCard(
        context: Context,
        playerScore: Long,
        rivalScore: Long,
        maxCombo: Int,
        linesCleared: Int,
        isVictory: Boolean
    ) {
        val width = 1080
        val height = 1350 // 4:5 Social Media Portrait Ratio
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1. Background Cyber Canvas
        val bgPaint = Paint().apply { color = Color.parseColor("#050B14") }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // 2. Outer Neon Grid Border
        val borderPaint = Paint().apply {
            color = if (isVictory) Color.parseColor("#00E5FF") else Color.parseColor("#FF0055")
            style = Paint.Style.STROKE
            strokeWidth = 12f
        }
        canvas.drawRoundRect(24f, 24f, width - 24f, height - 24f, 32f, 32f, borderPaint)

        // 3. Header Title
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 64f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("GRID SURGE // BLITZ CLASH", width / 2f, 160f, titlePaint)

        val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isVictory) Color.parseColor("#00E5FF") else Color.parseColor("#FF0055")
            textSize = 82f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(if (isVictory) "CLASH VICTORY" else "RIVAL OVERCLOCKED", width / 2f, 270f, bannerPaint)

        // 4. Head-to-Head Score Cards
        val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            textSize = 96f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val formattedScore = String.format(Locale.US, "%,d", playerScore)
        canvas.drawText(formattedScore, width * 0.28f, 520f, scorePaint)

        val rivalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF0055")
            textSize = 96f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val formattedRival = String.format(Locale.US, "%,d", rivalScore)
        canvas.drawText(formattedRival, width * 0.72f, 520f, rivalPaint)

        val vsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.GRAY
            textSize = 48f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("VS", width / 2f, 510f, vsPaint)

        // 5. Stat Badges
        val statLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8090A0")
            textSize = 40f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("MAX SURGE STREAK: x$maxCombo", width / 2f, 780f, statLabelPaint)
        canvas.drawText("LINES CLEARED: $linesCleared", width / 2f, 860f, statLabelPaint)

        // 6. Save and Dispatch Native Share Intent
        try {
            val cachePath = File(context.cacheDir, "images").apply { mkdirs() }
            val file = File(cachePath, "grid_surge_clash_card.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }

            val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_TEXT, "I just scored $playerScore pts in Grid Surge 1v1 Blitz Clash! Can you beat me?")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share Neural Battle Dossier"))
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    fun generateAndSharePeakTurnCard(
        context: Context,
        modeLabel: String,
        prePeakGrid: IntArray,
        peakOffsets: List<Pair<Int, Int>>,
        targetRow: Int,
        targetCol: Int,
        peakColorInt: Int,
        peakPoints: Long,
        linesCleared: Int,
        comboStreak: Int,
        finalScore: Long
    ) {
        val width = 1080
        val height = 1350 // 4:5 Social Media Portrait Ratio
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1. Deep Cyber Backdrop & Scanlines
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                Color.parseColor("#040812"),
                Color.parseColor("#0B1628"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val scanlinePaint = Paint().apply {
            color = Color.argb(18, 0, 229, 255)
            strokeWidth = 2f
        }
        var sy = 36f
        while (sy < height) {
            canvas.drawLine(0f, sy, width.toFloat(), sy, scanlinePaint)
            sy += 24f
        }

        // 2. Outer Gold-to-Cyan Accent Frame
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                Color.parseColor("#FFD700"),
                Color.parseColor("#00E5FF"),
                Shader.TileMode.CLAMP
            )
            style = Paint.Style.STROKE
            strokeWidth = 10f
        }
        canvas.drawRoundRect(28f, 28f, width - 28f, height - 28f, 36f, 36f, framePaint)

        // 3. Header & Peak Telemetry Badges
        val eyebrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            textSize = 36f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.14f
        }
        canvas.drawText("GRID SURGE // PEAK TURN", width / 2f, 118f, eyebrowPaint)

        val modePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9DB2CE")
            textSize = 28f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(modeLabel.uppercase(Locale.US), width / 2f, 166f, modePaint)

        val heroPtsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFD700")
            textSize = 94f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "+${String.format(Locale.US, "%,d", peakPoints)} PTS",
            width / 2f,
            274f,
            heroPtsPaint
        )

        val subBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 36f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val safeStreak = maxOf(1, comboStreak)
        val clearTag = if (linesCleared > 0) "${linesCleared}L CLEAR" else "TACTICAL DROP"
        canvas.drawText("x$safeStreak SURGE // $clearTag", width / 2f, 336f, subBadgePaint)

        // 4. Reconstruct Pre-Peak + Peak Placed Piece Grid
        val snapshotGrid = IntArray(64) { idx -> prePeakGrid.getOrElse(idx) { 0 } }
        val peakPlacedIndices = HashSet<Int>(peakOffsets.size)
        val resolvedPeakColor = if (peakColorInt != 0) peakColorInt else Color.parseColor("#00E5FF")
        peakOffsets.forEach { (dr, dc) ->
            val r = targetRow + dr
            val c = targetCol + dc
            if (r in 0 until 8 && c in 0 until 8) {
                val idx = r * 8 + c
                snapshotGrid[idx] = resolvedPeakColor
                peakPlacedIndices.add(idx)
            }
        }

        val completedRows = (0 until 8).filter { r -> (0 until 8).all { c -> snapshotGrid[r * 8 + c] != 0 } }
        val completedCols = (0 until 8).filter { c -> (0 until 8).all { r -> snapshotGrid[r * 8 + c] != 0 } }

        // 5. Draw 8x8 Matrix Card (680 x 680 centered)
        val boardSize = 680f
        val boardLeft = (width - boardSize) / 2f
        val boardTop = 412f
        val boardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#071020")
        }
        val boardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D3354")
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        canvas.drawRoundRect(
            boardLeft - 14f,
            boardTop - 14f,
            boardLeft + boardSize + 14f,
            boardTop + boardSize + 14f,
            24f,
            24f,
            boardBgPaint
        )
        canvas.drawRoundRect(
            boardLeft - 14f,
            boardTop - 14f,
            boardLeft + boardSize + 14f,
            boardTop + boardSize + 14f,
            24f,
            24f,
            boardBorderPaint
        )

        val gap = 8f
        val cellSize = (boardSize - gap * 9f) / 8f
        val emptyCellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#101D32") }
        val blockPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
        }
        val rect = RectF()

        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val left = boardLeft + gap + c * (cellSize + gap)
                val top = boardTop + gap + r * (cellSize + gap)
                rect.set(left, top, left + cellSize, top + cellSize)
                val idx = r * 8 + c
                val cellColor = snapshotGrid[idx]

                if (cellColor == 0) {
                    canvas.drawRoundRect(rect, 10f, 10f, emptyCellPaint)
                } else {
                    blockPaint.color = cellColor
                    canvas.drawRoundRect(rect, 10f, 10f, blockPaint)
                    if (idx in peakPlacedIndices) {
                        canvas.drawRoundRect(rect, 10f, 10f, highlightPaint)
                    }
                }
            }
        }

        // Laser Beam Overlays on Completed Lines
        val beamFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 255, 215, 0)
        }
        val beamCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 255, 255, 255)
            strokeWidth = 4f
        }
        completedRows.forEach { r ->
            val top = boardTop + gap + r * (cellSize + gap)
            val cy = top + cellSize / 2f
            canvas.drawRoundRect(boardLeft, top, boardLeft + boardSize, top + cellSize, 10f, 10f, beamFillPaint)
            canvas.drawLine(boardLeft, cy, boardLeft + boardSize, cy, beamCorePaint)
        }
        completedCols.forEach { c ->
            val left = boardLeft + gap + c * (cellSize + gap)
            val cx = left + cellSize / 2f
            canvas.drawRoundRect(left, boardTop, left + cellSize, boardTop + boardSize, 10f, 10f, beamFillPaint)
            canvas.drawLine(cx, boardTop, cx, boardTop + boardSize, beamCorePaint)
        }

        // 6. Footer Final Score & Branding
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 42f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "FINAL SCORE: ${String.format(Locale.US, "%,d", finalScore)}",
            width / 2f,
            1210f,
            footerPaint
        )

        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6A84A8")
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("NEURAL REPLAY // COM.GRIDSURGE.GAME", width / 2f, 1266f, tagPaint)

        // 7. Write PNG and launch System Share Sheet
        try {
            val cachePath = File(context.cacheDir, "images").apply { mkdirs() }
            val file = File(cachePath, "grid_surge_peak_turn_card.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }

            val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Dropped a +${String.format(Locale.US, "%,d", peakPoints)} pt Peak Turn (x$safeStreak Surge) in Grid Surge! Final score: ${String.format(Locale.US, "%,d", finalScore)}"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share Peak Turn Highlight"))
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }
}
