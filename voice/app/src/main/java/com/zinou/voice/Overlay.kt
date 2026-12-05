package com.zinou.voice

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.abs
import kotlin.math.sin

/** زر عائم فوق كل التطبيقات: يُظهر حالة المساعد، والضغط عليه يبدأ/ينهي المحادثة */
class Overlay(private val ctx: Context) {

    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: Orb? = null
    private val listener: (VState, String) -> Unit = { s, _ -> view?.state = s }

    fun show() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(ctx)) return
        val size = (64 * ctx.resources.displayMetrics.density).toInt()
        val lp = WindowManager.LayoutParams(size, size,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = ctx.resources.displayMetrics.widthPixels - size - 24
            y = ctx.resources.displayMetrics.heightPixels / 3
        }
        val v = Orb(ctx)
        attachDrag(v, lp)
        try { wm.addView(v, lp); view = v; Bus.listen(listener) } catch (e: Exception) { }
    }

    fun hide() {
        Bus.unlisten(listener)
        view?.let { try { wm.removeView(it) } catch (e: Exception) {} }
        view = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDrag(v: View, lp: WindowManager.LayoutParams) {
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - tx; val dy = e.rawY - ty
                    if (abs(dx) > 12 || abs(dy) > 12) moved = true
                    if (moved) { lp.x = sx + dx.toInt(); lp.y = sy + dy.toInt(); try { wm.updateViewLayout(v, lp) } catch (_: Exception) {} }
                }
                MotionEvent.ACTION_UP -> if (!moved) VoiceService.start(ctx, VoiceService.ACTION_TALK)
            }
            true
        }
    }

    private class Orb(ctx: Context) : View(ctx) {
        var state = VState.OFF
            set(value) { field = value; invalidate() }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val t0 = System.currentTimeMillis()

        override fun onDraw(c: Canvas) {
            val w = width / 2f
            val (a, b) = when (state) {
                VState.LISTENING -> Color.parseColor("#2FA8FF") to Color.parseColor("#7B3FF2")
                VState.SPEAKING -> Color.parseColor("#3DDC97") to Color.parseColor("#1F8FE8")
                VState.CONNECTING, VState.LOADING -> Color.parseColor("#FFB547") to Color.parseColor("#7B3FF2")
                VState.ERROR -> Color.parseColor("#FF5C6A") to Color.parseColor("#7B3FF2")
                else -> Color.parseColor("#7B3FF2") to Color.parseColor("#1F8FE8")
            }
            val active = state == VState.LISTENING || state == VState.SPEAKING || state == VState.CONNECTING
            val pulse = if (active) (sin((System.currentTimeMillis() - t0) / 180.0) * 0.08 + 0.92).toFloat() else 0.82f
            p.shader = RadialGradient(w, w, w, a, b, Shader.TileMode.CLAMP)
            p.alpha = if (active) 255 else 200
            c.drawCircle(w, w, w * pulse, p)
            p.shader = null; p.color = Color.WHITE; p.alpha = 255
            // ميكروفون صغير
            val r = w * 0.18f
            c.drawRoundRect(w - r, w - r * 2.2f, w + r, w + r * 0.6f, r, r, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = w * 0.08f
            c.drawArc(w - r * 1.8f, w - r * 1.6f, w + r * 1.8f, w + r * 1.4f, 20f, 140f, false, p)
            c.drawLine(w, w + r * 1.4f, w, w + r * 2.2f, p)
            p.style = Paint.Style.FILL
            if (active) postInvalidateDelayed(40)
        }
    }
}
