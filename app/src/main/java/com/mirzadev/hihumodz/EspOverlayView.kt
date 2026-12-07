package com.mirzadev.hihumodz

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.util.Log
import android.view.View
import java.util.Locale

class EspOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // AimLine: garis hijau ke musuh terdekat (cikal bakal aimbot, tanpa dot)
    private val aimPaint = Paint().apply {
        color = Color.GREEN
        strokeWidth = 5f
        style = Paint.Style.STROKE
        isAntiAlias = true
    }

    // ESP Line: garis putih 2.0 ke semua musuh, dari atas tengah layar
    private val espPaint = Paint().apply {
        color = Color.WHITE
        strokeWidth = 2.0f
        style = Paint.Style.STROKE
        isAntiAlias = true
    }

    // ESP Box: kotak putih, stroke 2.0
    private val boxPaint = Paint().apply {
        color = Color.WHITE
        strokeWidth = 2.0f
        style = Paint.Style.STROKE
        isAntiAlias = true
    }

    // Health Bar: background abu gelap + fill hijau/merah (diisi penuh)
    private val healthBgPaint = Paint().apply {
        color = Color.DKGRAY
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val healthFillPaint = Paint().apply {
        color = Color.GREEN
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    // Label jarak di bawah kotak
    private val labelPaint = Paint().apply {
        color = Color.WHITE
        textSize = 10f
        isAntiAlias = true
    }

    private val enemyLock = Any()
    private val enemies = mutableListOf<EnemyData>()
    private var espEnabled = false
    private var espBoxEnabled = false
    private var espHealthEnabled = false

    // --- AimLine state (musuh terdekat, 1 target) ---
    private var aimX = -1f
    private var aimY = -1f
    private var aimValid = false

    fun updateAimTarget(x: Float, y: Float, isValid: Boolean) {
        aimX = x
        aimY = y
        aimValid = isValid
        postInvalidate()
    }

    fun clearAimTarget() {
        if (aimValid) {
            aimValid = false
            postInvalidate()
        }
    }

    fun updateEnemies(list: List<EnemyData>, enabled: Boolean) {
        synchronized(enemyLock) {
            enemies.clear()
            enemies.addAll(list)
        }
        espEnabled = enabled

        // Log koordinat kepala/kaki buat cek stabilitas & proporsi (persiapan ESP Box)
        for (e in list) {
            Log.d(
                "ESP_BOX_DEBUG",
                "Head: ${e.headX}, ${e.headY} | Foot: ${e.footX}, ${e.footY} | HP: ${e.hp} | ${e.name} | ${e.dist}m"
            )
        }

        postInvalidate()
    }

    fun clearEnemies() {
        synchronized(enemyLock) { enemies.clear() }
        postInvalidate()
    }

    fun clearTarget() {
        aimValid = false
        synchronized(enemyLock) { enemies.clear() }
        postInvalidate()
    }

    fun setEspBoxEnabled(enabled: Boolean) {
        espBoxEnabled = enabled
        postInvalidate()
    }

    fun setEspHealthEnabled(enabled: Boolean) {
        espHealthEnabled = enabled
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val screenWidth = width.toFloat()
        val screenHeight = height.toFloat()

        // Basis koordinat engine 1920x1080; diskalakan ke ukuran layar HP
        val scaleX = if (screenWidth > 0f) screenWidth / 1920.0f else 1f
        val scaleY = if (screenHeight > 0f) screenHeight / 1080.0f else 1f

        // 1) ESP Line: semua musuh, putih 2.0, asal dari atas tengah (960, 0) basis 1920x1080
        if (espEnabled) {
            val snapshot = synchronized(enemyLock) { enemies.toList() }
            if (snapshot.isNotEmpty()) {
                val originX = 960.0f * scaleX
                val originY = 0.0f
                espPaint.color = Color.WHITE
                espPaint.strokeWidth = 2.0f

                for (enemy in snapshot) {
                    val targetX = enemy.headX * scaleX
                    val targetY = enemy.headY * scaleY
                    canvas.drawLine(originX, originY, targetX, targetY, espPaint)
                }
            }
        }

        // 2) Per-musuh: dimensi box dihitung dulu (tetap valid walau Box OFF), lalu:
        //    Background Bar -> Health Fill -> ESP Box -> Teks Jarak
        val snapshot = synchronized(enemyLock) { enemies.toList() }
        for (enemy in snapshot) {
            val scaledHeadX = enemy.headX * scaleX
            val scaledHeadY = enemy.headY * scaleY
            val scaledFootY = enemy.footY * scaleY

            val boxHeight = scaledFootY - scaledHeadY
            if (boxHeight <= 0f) continue // frame tidak valid (intro kamera dsb.)

            val boxWidth = boxHeight * 0.45f // proporsi lebar badan
            val left = scaledHeadX - boxWidth / 2f
            val top = scaledHeadY
            val right = scaledHeadX + boxWidth / 2f
            val bottom = scaledFootY

            // 2a) Health Bar: background abu-abu gelap dulu, lalu fill sesuai HP
            if (espHealthEnabled) {
                val barLeft = left - 15f
                val barRight = barLeft + 6f
                canvas.drawRect(barLeft, top, barRight, bottom, healthBgPaint)

                val hpPercent = (enemy.hp / 200.0f).coerceIn(0f, 1f)
                val currentHealthHeight = boxHeight * hpPercent
                val healthTop = bottom - currentHealthHeight
                healthFillPaint.color = if (enemy.hp > 75) Color.GREEN else Color.RED
                canvas.drawRect(barLeft, healthTop, barRight, bottom, healthFillPaint)
            }

            // 2b) ESP Box putih
            if (espBoxEnabled) {
                boxPaint.color = Color.WHITE
                boxPaint.strokeWidth = 2.0f
                canvas.drawRect(left, top, right, bottom, boxPaint)
            }

            // 2c) Teks jarak di bawah kotak
            val label = String.format(Locale.US, "%.1fm", enemy.dist)
            val labelX = scaledHeadX - labelPaint.measureText(label) / 2f
            val labelY = bottom + 12f
            canvas.drawText(label, labelX, labelY, labelPaint)
        }

        // 3) AimLine: musuh terdekat, garis hijau dari crosshair tengah layar (dot merah dihapus)
        if (aimValid && aimX != -1f && aimY != -1f) {
            val finalX = aimX * scaleX
            val finalY = aimY * scaleY
            val centerX = screenWidth / 2f
            val centerY = screenHeight / 2f

            aimPaint.color = Color.GREEN
            aimPaint.strokeWidth = 5f
            canvas.drawLine(centerX, centerY, finalX, finalY, aimPaint)
        }
    }
}
