package com.vega.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.view.MotionEvent
import android.view.View
import com.vega.vehicle.CarState
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Small procedural 3D mesh, depth-sorted onto Canvas. Generic demonstration car, not a Nano model. */
internal class VehicleView(context: Context) : View(context) {
    private data class Vertex(val x: Float, val y: Float, val z: Float)
    private data class Face(val vertices: List<Vertex>, val color: Int, val window: String? = null)
    private data class RenderFace(val path: Path, val color: Int)
    private var rendered = emptyList<RenderFace>()
    var onWindowTap: ((String) -> Unit)? = null
    var day = false
        set(value) { if (field != value) { field = value; rebuildScene(); invalidate() } }
    var interactive = true
    private var target = CarState()
    private var displayed = target.windows.mapValues { it.value.toFloat() }
    var carState: CarState
        get() = target
        set(value) {
            if (target == value) return
            val before = displayed.toMap()
            target = value
            motion?.cancel()
            if (!isShown || !ValueAnimator.areAnimatorsEnabled()) { displayed = value.windows.mapValues { it.value.toFloat() }; rebuildScene(); invalidate(); return }
            motion = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 280
                addUpdateListener { animator ->
                    val fraction = animator.animatedValue as Float
                    displayed = value.windows.mapValues { (key, pct) -> (before[key] ?: 0f) + (pct - (before[key] ?: 0f)) * fraction }
                    rebuildScene()
                    invalidate()
                }
                start()
            }
        }
    private var motion: ValueAnimator? = null
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = resources.displayMetrics.density * .8f }
    private var yaw = -.62f
    private var downX = 0f
    private var downY = 0f
    private var startYaw = yaw
    private var dragged = false
    private val hitPaths = mutableListOf<Pair<String, android.graphics.Region>>()

    init {
        contentDescription = "Generic 3D simulated car. Drag to rotate. Window controls are available below."
        isFocusable = true
    }
    override fun onDetachedFromWindow() { motion?.cancel(); super.onDetachedFromWindow() }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!interactive) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = event.x; downY = event.y; startYaw = yaw; dragged = false; return true }
            MotionEvent.ACTION_MOVE -> {
                if (abs(event.x - downX) > 12 * resources.displayMetrics.density) {
                    dragged = true
                    parent.requestDisallowInterceptTouchEvent(true)
                    yaw = startYaw + (event.x - downX) / width.coerceAtLeast(1) * 4f
                    rebuildScene()
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                parent.requestDisallowInterceptTouchEvent(false)
                if (!dragged && abs(event.y - downY) < 12 * resources.displayMetrics.density) {
                    hitPaths.asReversed().firstOrNull { it.second.contains(event.x.toInt(), event.y.toInt()) }?.first?.let { onWindowTap?.invoke(it) }
                    performClick()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> { parent.requestDisallowInterceptTouchEvent(false); return true }
        }
        return super.onTouchEvent(event)
    }
    override fun performClick(): Boolean { super.performClick(); return true }
    private fun rotate(v: Vertex): Vertex {
        val x = v.x * cos(yaw) + v.z * sin(yaw)
        val z = -v.x * sin(yaw) + v.z * cos(yaw)
        val pitch = .4f
        return Vertex(x, v.y * cos(pitch) - z * sin(pitch), v.y * sin(pitch) + z * cos(pitch))
    }
    private fun project(v: Vertex): PointF {
        val scale = minOf(width / 5.8f, height / 3.1f)
        return PointF(width / 2f + v.x * scale, height * .72f - v.y * scale)
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { rebuildScene() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        fill.color = if (day) Color.argb(18,40,30,20) else Color.argb(105,0,0,0)
        canvas.drawOval(width * .12f, height * .66f, width * .88f, height * .91f, fill)
        edge.color = Color.argb(55,241,211,174)
        for (face in rendered) {
            fill.color = face.color
            canvas.drawPath(face.path, fill)
            canvas.drawPath(face.path, edge)
        }
    }
    // Geometry and hit regions rebuild only on size, rotation, or an actual vehicle change.
    private fun rebuildScene() {
        if (width == 0 || height == 0) return
        hitPaths.clear()
        val faces = mutableListOf<Face>()
        fun cuboid(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, color: Int) {
            val v = listOf(Vertex(x0,y0,z0), Vertex(x1,y0,z0), Vertex(x1,y1,z0), Vertex(x0,y1,z0), Vertex(x0,y0,z1), Vertex(x1,y0,z1), Vertex(x1,y1,z1), Vertex(x0,y1,z1))
            listOf(listOf(0,1,2,3),listOf(4,7,6,5),listOf(0,4,5,1),listOf(3,2,6,7),listOf(0,3,7,4),listOf(1,5,6,2)).forEachIndexed { i, ids ->
                val shade = floatArrayOf(.8f,.65f,.5f,1.15f,.85f,1f)[i]
                fun channel(n: Int) = (n * shade).toInt().coerceIn(0,255)
                faces += Face(ids.map { v[it] }, Color.rgb(channel(Color.red(color)),channel(Color.green(color)),channel(Color.blue(color))))
            }
        }
        val body = if (day) Color.rgb(174,140,105) else Color.rgb(164,127,92)
        cuboid(-.95f,.35f,-2.05f,.95f,.85f,2.05f,body)
        cuboid(-.91f,.85f,-1.95f,.91f,.94f,-.95f,body)
        cuboid(-.84f,.85f,1.25f,.84f,1f,1.96f,body)
        cuboid(-.74f,1.45f,-.55f,.74f,1.56f,1.02f,body)
        for (x in listOf(-1.02f,.78f)) for (z in listOf(-1.28f,1.26f)) {
            cuboid(x,.07f,z-.34f,x+.24f,.65f,z+.34f,Color.rgb(29,31,33))
            cuboid(x-.012f,.22f,z-.19f,x+.252f,.5f,z+.19f,Color.rgb(102,104,105))
        }
        // Four window panes descend independently in response to the simulated vehicle state.
        for ((side, x) in listOf("left" to -.955f,"right" to .955f)) {
            for ((front, z0, z1) in listOf(Triple(true,-.88f,.08f),Triple(false,.16f,1.17f))) {
                val key = if (front) { if (side == "right") "driver" else "passenger" } else "rear_$side"
                val amount = (displayed[key] ?: 0f) / 100f
                val low = .9f
                val high = 1.42f
                // Dark cabin stays in place when the glass is lowered.
                val opening = listOf(Vertex(x,low,z0),Vertex(x,low,z1),Vertex(x,high,z1-.13f),Vertex(x,high,z0+.18f))
                faces += Face(opening, Color.rgb(23,31,37), key)
                val paneTop = high - amount * (high-low)
                if (amount < .98f) faces += Face(listOf(Vertex(x*1.002f,low,z0),Vertex(x*1.002f,low,z1),Vertex(x*1.002f,paneTop,z1-.13f*(1-amount)),Vertex(x*1.002f,paneTop,z0+.18f*(1-amount))), Color.rgb(79,111,122), key)
            }
        }
        faces += Face(listOf(Vertex(-.91f,.91f,-.98f),Vertex(.91f,.91f,-.98f),Vertex(.73f,1.45f,-.56f),Vertex(-.73f,1.45f,-.56f)),Color.rgb(62,91,104))
        faces += Face(listOf(Vertex(-.74f,1.45f,1.03f),Vertex(.74f,1.45f,1.03f),Vertex(.85f,.99f,1.34f),Vertex(-.85f,.99f,1.34f)),Color.rgb(50,71,81))
        cuboid(-.83f,.55f,-2.075f,-.4f,.72f,-2.06f,Color.rgb(245,220,167))
        cuboid(.4f,.55f,-2.075f,.83f,.72f,-2.06f,Color.rgb(245,220,167))
        val rotated = faces.map { face -> face.copy(vertices = face.vertices.map(::rotate)) }.sortedBy { it.vertices.map(Vertex::z).average() }
        val prepared = ArrayList<RenderFace>(rotated.size)
        for (face in rotated) {
            val path = Path()
            face.vertices.map(::project).forEachIndexed { index, p -> if (index == 0) path.moveTo(p.x,p.y) else path.lineTo(p.x,p.y) }
            path.close()
            prepared += RenderFace(path, face.color)
            // Any front-most non-window face occludes a window hit target too.
            val region = android.graphics.Region().apply { setPath(path,android.graphics.Region(0,0,width,height)) }
            for ((_, existing) in hitPaths) existing.op(region, android.graphics.Region.Op.DIFFERENCE)
            face.window?.let { hitPaths += it to region }
        }
        rendered = prepared
    }
}
