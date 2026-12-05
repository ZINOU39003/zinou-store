package com.zinou.voice

import android.content.Context
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * التحكم في السيارة عبر واجهة Android Automotive القياسية (CarPropertyManager).
 * نستعمل الانعكاس (reflection) حتى يعمل التطبيق أيضاً على الأجهزة التي لا تحتوي android.car.
 */
class CarBridge(private val ctx: Context) {

    companion object {
        // معرّفات VehiclePropertyIds القياسية
        const val WINDOW_POS = 0x13400BC0
        const val HVAC_POWER_ON = 0x15200510
        const val HVAC_AC_ON = 0x15200505
        const val HVAC_AUTO_ON = 0x1520050A
        const val HVAC_RECIRC_ON = 0x15200508
        const val HVAC_FAN_SPEED = 0x15400500
        const val HVAC_TEMPERATURE_SET = 0x15600503
        const val HVAC_TEMPERATURE_CURRENT = 0x15600502
        const val HVAC_DEFROSTER = 0x13200504
        const val HVAC_SEAT_TEMPERATURE = 0x1540050B
        const val HVAC_SEAT_VENTILATION = 0x15400513
        const val HVAC_STEERING_WHEEL_HEAT = 0x1140050D
        const val FUEL_LEVEL = 0x11600307
        const val INFO_FUEL_CAPACITY = 0x11600104
        const val EV_BATTERY_LEVEL = 0x11600309
        const val RANGE_REMAINING = 0x11600308
        const val PERF_ODOMETER = 0x11600204
        const val PERF_VEHICLE_SPEED = 0x11600207
        const val ENV_OUTSIDE_TEMPERATURE = 0x11600703
        const val TIRE_PRESSURE = 0x17600309

        // مناطق النوافذ (VehicleAreaWindow)
        const val W_DRIVER = 0x10
        const val W_PASSENGER = 0x40
        const val W_REAR_LEFT = 0x100
        const val W_REAR_RIGHT = 0x400
        const val W_ROOF = 0x10000
        const val W_ROOF2 = 0x20000
        // مناطق المقاعد (VehicleAreaSeat)
        const val S_DRIVER = 0x1
        const val S_PASSENGER = 0x4
        // العجلات
        val WHEELS = linkedMapOf(0x1 to "front_left", 0x2 to "front_right", 0x10 to "rear_left", 0x20 to "rear_right")

        val NAMES = mapOf(
            WINDOW_POS to "WINDOW_POS", HVAC_POWER_ON to "HVAC_POWER_ON", HVAC_AC_ON to "HVAC_AC_ON",
            HVAC_AUTO_ON to "HVAC_AUTO_ON", HVAC_RECIRC_ON to "HVAC_RECIRC_ON", HVAC_FAN_SPEED to "HVAC_FAN_SPEED",
            HVAC_TEMPERATURE_SET to "HVAC_TEMPERATURE_SET", HVAC_TEMPERATURE_CURRENT to "HVAC_TEMPERATURE_CURRENT",
            HVAC_DEFROSTER to "HVAC_DEFROSTER", HVAC_SEAT_TEMPERATURE to "HVAC_SEAT_TEMPERATURE",
            HVAC_SEAT_VENTILATION to "HVAC_SEAT_VENTILATION", HVAC_STEERING_WHEEL_HEAT to "HVAC_STEERING_WHEEL_HEAT",
            FUEL_LEVEL to "FUEL_LEVEL", INFO_FUEL_CAPACITY to "INFO_FUEL_CAPACITY", EV_BATTERY_LEVEL to "EV_BATTERY_LEVEL",
            RANGE_REMAINING to "RANGE_REMAINING", PERF_ODOMETER to "PERF_ODOMETER", PERF_VEHICLE_SPEED to "PERF_VEHICLE_SPEED",
            ENV_OUTSIDE_TEMPERATURE to "ENV_OUTSIDE_TEMPERATURE", TIRE_PRESSURE to "TIRE_PRESSURE",
        )
    }

    private var car: Any? = null
    private var mgr: Any? = null
    private var configs: Map<Int, Any>? = null
    var lastError: String? = null; private set

    @Synchronized
    fun connect(): Boolean {
        if (mgr != null) return true
        return try {
            val carCls = Class.forName("android.car.Car")
            car = carCls.getMethod("createCar", Context::class.java).invoke(null, ctx)
            mgr = carCls.getMethod("getCarManager", String::class.java).invoke(car, "property")
            if (mgr == null) lastError = "CarPropertyManager غير متوفر"
            mgr != null
        } catch (e: ClassNotFoundException) {
            lastError = "هذا الجهاز ليس شاشة سيارة (android.car غير موجود)"; false
        } catch (e: Throwable) {
            lastError = (e.cause ?: e).toString(); false
        }
    }

    val connected get() = mgr != null

    @Synchronized
    private fun configs(): Map<Int, Any> {
        configs?.let { return it }
        val m = mgr ?: return emptyMap()
        val list = m.javaClass.getMethod("getPropertyList").invoke(m) as List<*>
        val map = list.filterNotNull().associateBy {
            it.javaClass.getMethod("getPropertyId").invoke(it) as Int
        }
        configs = map
        return map
    }

    fun has(prop: Int) = connect() && configs().containsKey(prop)

    fun areas(prop: Int): IntArray {
        val c = configs()[prop] ?: return IntArray(0)
        return c.javaClass.getMethod("getAreaIds").invoke(c) as IntArray
    }

    private fun range(prop: Int, area: Int): Pair<Number?, Number?> {
        val c = configs()[prop] ?: return null to null
        return try {
            val mn = c.javaClass.getMethod("getMinValue", Int::class.javaPrimitiveType).invoke(c, area) as? Number
            val mx = c.javaClass.getMethod("getMaxValue", Int::class.javaPrimitiveType).invoke(c, area) as? Number
            mn to mx
        } catch (e: Throwable) { null to null }
    }

    fun get(prop: Int, area: Int = 0): Any? {
        val m = mgr ?: return null
        return try {
            val v = try {
                m.javaClass.getMethod("getProperty", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                    .invoke(m, prop, area)
            } catch (e: NoSuchMethodException) {
                m.javaClass.getMethod("getProperty", Class::class.java, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                    .invoke(m, Any::class.java, prop, area)
            } ?: return null
            v.javaClass.getMethod("getValue").invoke(v)
        } catch (e: Throwable) {
            lastError = (e.cause ?: e).toString(); null
        }
    }

    private fun set(prop: Int, area: Int, value: Any): Boolean {
        val m = mgr ?: return false
        return try {
            val cls: Class<*> = when (value) {
                is Int -> Int::class.javaObjectType
                is Float -> Float::class.javaObjectType
                is Boolean -> Boolean::class.javaObjectType
                else -> value.javaClass
            }
            m.javaClass.getMethod("setProperty", Class::class.java, Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType, Any::class.java).invoke(m, cls, prop, area, value)
            true
        } catch (e: Throwable) {
            lastError = (e.cause ?: e).toString(); false
        }
    }

    private fun fail(msg: String) = JSONObject().put("ok", false).put("error", msg)
    private fun ok(msg: String) = JSONObject().put("ok", true).put("result", msg)
    private fun notSupported() = fail(if (!connect()) (lastError ?: "لا يوجد اتصال بالسيارة") else "هذه الخاصية غير مدعومة في هذه السيارة")
    private fun err() = fail(lastError?.let { if ("Security" in it) "لا توجد صلاحية للتحكم (صلاحية النظام مطلوبة)" else it } ?: "خطأ")

    private fun areaFor(prop: Int, bit: Int): Int? = areas(prop).firstOrNull { it and bit != 0 }

    // ---------------- النوافذ ----------------
    fun window(which: String, action: String, percent: Int?): JSONObject {
        if (!has(WINDOW_POS)) return notSupported()
        val bits = when (which) {
            "driver" -> listOf(W_DRIVER)
            "passenger" -> listOf(W_PASSENGER)
            "rear_left" -> listOf(W_REAR_LEFT)
            "rear_right" -> listOf(W_REAR_RIGHT)
            "rear" -> listOf(W_REAR_LEFT, W_REAR_RIGHT)
            "front" -> listOf(W_DRIVER, W_PASSENGER)
            else -> listOf(W_DRIVER, W_PASSENGER, W_REAR_LEFT, W_REAR_RIGHT)
        }
        var done = 0
        for (b in bits) {
            val area = areaFor(WINDOW_POS, b) ?: continue
            val (_, mx) = range(WINDOW_POS, area)
            val max = mx?.toInt() ?: 100
            val target = when (action) {
                "close" -> 0
                "half" -> max / 2
                "percent" -> ((percent ?: 50).coerceIn(0, 100) * max / 100.0).roundToInt()
                else -> max
            }
            if (set(WINDOW_POS, area, target)) done++
        }
        return if (done > 0) ok("$done window(s) $action") else if (bits.none { areaFor(WINDOW_POS, it) != null }) notSupported() else err()
    }

    fun sunroof(action: String): JSONObject = roof(W_ROOF, action)
    fun sunshade(action: String): JSONObject = roof(W_ROOF2, action)

    private fun roof(bit: Int, action: String): JSONObject {
        if (!has(WINDOW_POS)) return notSupported()
        val area = areaFor(WINDOW_POS, bit) ?: return notSupported()
        val (mn, mx) = range(WINDOW_POS, area)
        val target = when (action) {
            "close" -> 0
            "vent", "tilt" -> if ((mn?.toInt() ?: 0) < 0) mn!!.toInt() else (mx?.toInt() ?: 100) / 5
            "half" -> (mx?.toInt() ?: 100) / 2
            else -> mx?.toInt() ?: 100
        }
        return if (set(WINDOW_POS, area, target)) ok("roof $action") else err()
    }

    // ---------------- المكيف ----------------
    fun climate(power: Boolean?, temp: Double?, fan: Int?, ac: Boolean?, auto: Boolean?, recirc: Boolean?, side: String?): JSONObject {
        if (!connect()) return notSupported()
        val done = mutableListOf<String>()
        val failed = mutableListOf<String>()
        fun allAreas(p: Int) = areas(p).toList().ifEmpty { listOf(0) }
        fun sideAreas(p: Int): List<Int> = when (side) {
            "driver" -> listOfNotNull(areaFor(p, S_DRIVER))
            "passenger" -> listOfNotNull(areaFor(p, S_PASSENGER))
            else -> allAreas(p)
        }
        fun apply(name: String, p: Int, v: Any, areas: List<Int>) {
            if (!has(p)) { failed += "$name (غير مدعوم)"; return }
            if (areas.map { set(p, it, v) }.any { it }) done += name else failed += name
        }
        power?.let { apply("power", HVAC_POWER_ON, it, allAreas(HVAC_POWER_ON)) }
        ac?.let { apply("ac", HVAC_AC_ON, it, allAreas(HVAC_AC_ON)) }
        auto?.let { apply("auto", HVAC_AUTO_ON, it, allAreas(HVAC_AUTO_ON)) }
        recirc?.let { apply("recirculation", HVAC_RECIRC_ON, it, allAreas(HVAC_RECIRC_ON)) }
        temp?.let { apply("temperature", HVAC_TEMPERATURE_SET, it.toFloat(), sideAreas(HVAC_TEMPERATURE_SET)) }
        fan?.let { f ->
            if (has(HVAC_FAN_SPEED)) {
                val a = allAreas(HVAC_FAN_SPEED)
                val (mn, mx) = range(HVAC_FAN_SPEED, a.first())
                val v = f.coerceIn(mn?.toInt() ?: 1, mx?.toInt() ?: 7)
                apply("fan", HVAC_FAN_SPEED, v, a)
            } else failed += "fan (غير مدعوم)"
        }
        if (done.isEmpty() && failed.isEmpty()) return fail("لم يُطلب أي تغيير")
        return JSONObject().put("ok", done.isNotEmpty()).put("done", done.joinToString()).put("failed", failed.joinToString())
            .apply { if (done.isEmpty()) put("error", lastError ?: "failed") }
    }

    fun seat(seat: String, mode: String, level: Int): JSONObject {
        val prop = if (mode == "ventilation") HVAC_SEAT_VENTILATION else HVAC_SEAT_TEMPERATURE
        if (!has(prop)) return notSupported()
        val area = areaFor(prop, if (seat == "passenger") S_PASSENGER else S_DRIVER) ?: return notSupported()
        val (_, mx) = range(prop, area)
        val max = (mx?.toInt() ?: 3).coerceAtLeast(1)
        val v = (level.coerceIn(0, 3) * max / 3.0).roundToInt()
        return if (set(prop, area, v)) ok("seat $seat $mode $level") else err()
    }

    fun steeringHeat(on: Boolean): JSONObject {
        if (!has(HVAC_STEERING_WHEEL_HEAT)) return notSupported()
        val area = areas(HVAC_STEERING_WHEEL_HEAT).firstOrNull() ?: 0
        val (_, mx) = range(HVAC_STEERING_WHEEL_HEAT, area)
        return if (set(HVAC_STEERING_WHEEL_HEAT, area, if (on) (mx?.toInt() ?: 1).coerceAtLeast(1) else 0))
            ok("steering heat ${if (on) "on" else "off"}") else err()
    }

    // ---------------- معلومات السيارة ----------------
    fun info(): JSONObject {
        if (!connect()) return notSupported()
        val o = JSONObject().put("ok", true)
        fun num(p: Int, area: Int = 0) = if (has(p)) (get(p, area) as? Number)?.toDouble() else null
        val fuel = num(FUEL_LEVEL); val cap = num(INFO_FUEL_CAPACITY)
        if (fuel != null) {
            o.put("fuel_liters", (fuel / 1000.0).r1())
            if (cap != null && cap > 0) o.put("fuel_percent", (fuel / cap * 100).roundToInt())
        }
        num(EV_BATTERY_LEVEL)?.let { o.put("battery_wh", it.roundToInt()) }
        num(RANGE_REMAINING)?.let { o.put("range_km", (it / 1000.0).roundToInt()) }
        num(PERF_ODOMETER)?.let { o.put("odometer_km", it.roundToInt()) }
        num(PERF_VEHICLE_SPEED)?.let { o.put("speed_kmh", (it * 3.6).roundToInt()) }
        num(ENV_OUTSIDE_TEMPERATURE)?.let { o.put("outside_temp_c", it.r1()) }
        if (has(HVAC_TEMPERATURE_CURRENT)) {
            areas(HVAC_TEMPERATURE_CURRENT).firstOrNull()?.let { a -> num(HVAC_TEMPERATURE_CURRENT, a)?.let { o.put("cabin_temp_c", it.r1()) } }
        }
        if (has(TIRE_PRESSURE)) {
            val t = JSONObject()
            for ((bit, name) in WHEELS) {
                val a = areaFor(TIRE_PRESSURE, bit) ?: continue
                num(TIRE_PRESSURE, a)?.let { t.put(name + "_bar", (it / 100.0).r1()) }
            }
            if (t.length() > 0) o.put("tire_pressure", t)
        }
        if (o.length() <= 1) return fail(lastError ?: "لا تتوفر معلومات")
        return o
    }

    /** قائمة كل الخصائص المتوفرة — للتشخيص */
    fun diagnostics(): String {
        if (!connect()) return "❌ ${lastError}"
        return try {
            val sb = StringBuilder("✅ متصل بالسيارة — ${configs().size} خاصية\n\n")
            for ((id, _) in configs().toSortedMap()) {
                val name = NAMES[id] ?: "0x" + Integer.toHexString(id).uppercase()
                val ar = areas(id).joinToString(",") { "0x" + Integer.toHexString(it) }
                sb.append(name).append("  [").append(ar).append("]\n")
            }
            sb.toString()
        } catch (e: Throwable) {
            "❌ ${(e.cause ?: e)}"
        }
    }

    private fun Double.r1() = (this * 10).roundToInt() / 10.0
}
