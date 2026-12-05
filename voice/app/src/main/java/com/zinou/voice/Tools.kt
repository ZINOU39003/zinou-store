package com.zinou.voice

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** الوظائف التي يستطيع Gemini استدعاءها */
class Tools(ctx: Context, private val onEnd: () -> Unit) {

    val car = CarBridge(ctx)
    private val apps = AppControl(ctx)

    companion object {
        private fun p(type: String, desc: String, enum: List<String>? = null) = JSONObject()
            .put("type", type).put("description", desc)
            .apply { enum?.let { put("enum", JSONArray(it)) } }

        private fun fn(name: String, desc: String, props: Map<String, JSONObject> = emptyMap(), required: List<String> = emptyList()) =
            JSONObject().put("name", name).put("description", desc).apply {
                if (props.isNotEmpty()) put("parameters", JSONObject().put("type", "OBJECT")
                    .put("properties", JSONObject().apply { props.forEach { (k, v) -> put(k, v) } })
                    .put("required", JSONArray(required)))
            }

        fun declarations(): JSONArray = JSONArray()
            .put(fn("control_window", "Open or close a car window or all windows.",
                mapOf("window" to p("STRING", "Which window", listOf("driver", "passenger", "rear_left", "rear_right", "front", "rear", "all")),
                    "action" to p("STRING", "open, close, half (open halfway) or percent", listOf("open", "close", "half", "percent")),
                    "percent" to p("INTEGER", "Opening 0-100, only with action=percent")),
                listOf("window", "action")))
            .put(fn("control_sunroof", "Panoramic sunroof: open, close or vent (tilt).",
                mapOf("action" to p("STRING", "Action", listOf("open", "close", "vent", "half"))), listOf("action")))
            .put(fn("control_sunshade", "Sunroof shade (curtain): open or close. The sunroof must be closed before closing the shade.",
                mapOf("action" to p("STRING", "Action", listOf("open", "close"))), listOf("action")))
            .put(fn("control_climate", "Air conditioning / climate. Only send the parameters the user asked for.",
                mapOf("power" to p("BOOLEAN", "Turn climate on/off"),
                    "temperature" to p("NUMBER", "Target temperature in °C (16-30)"),
                    "fan_speed" to p("INTEGER", "Fan speed 1-7"),
                    "ac" to p("BOOLEAN", "A/C compressor on/off"),
                    "auto" to p("BOOLEAN", "Automatic mode"),
                    "recirculation" to p("BOOLEAN", "Air recirculation"),
                    "side" to p("STRING", "Which side for temperature", listOf("all", "driver", "passenger")))))
            .put(fn("control_seat", "Front seat heating or ventilation, level 0 (off) to 3.",
                mapOf("seat" to p("STRING", "Seat", listOf("driver", "passenger")),
                    "mode" to p("STRING", "Mode", listOf("heat", "ventilation")),
                    "level" to p("INTEGER", "0-3")), listOf("seat", "mode", "level")))
            .put(fn("steering_wheel_heat", "Turn steering wheel heating on or off.",
                mapOf("on" to p("BOOLEAN", "true = on")), listOf("on")))
            .put(fn("set_media_volume", "Set music/radio volume in percent.",
                mapOf("percent" to p("INTEGER", "0-100")), listOf("percent")))
            .put(fn("open_app", "Open an app on the head unit (navigation, music, radio, settings, YouTube, Waze...). Give the name as the user said it.",
                mapOf("name" to p("STRING", "App name")), listOf("name")))
            .put(fn("close_app", "Close an app. name = app name, or 'current' for the app on screen.",
                mapOf("name" to p("STRING", "App name or 'current'")), listOf("name")))
            .put(fn("go_home", "Go back to the home screen."))
            .put(fn("search_youtube", "Search YouTube on the car screen.",
                mapOf("query" to p("STRING", "Search text")), listOf("query")))
            .put(fn("search_maps", "Search a place or address on the car map / start navigation.",
                mapOf("query" to p("STRING", "Place or address")), listOf("query")))
            .put(fn("get_vehicle_info", "Read car status: fuel, range, odometer, speed, temperatures, tire pressure."))
            .put(fn("end_conversation", "End the conversation when the user says thanks / that's all / bye / شكرا / صافي / خلاص / بسلامة / merci / c'est tout."))
    }

    fun run(name: String, a: JSONObject): JSONObject = try {
        when (name) {
            "control_window" -> car.window(a.optString("window", "all"), a.optString("action", "open"),
                if (a.has("percent")) a.optInt("percent") else null)
            "control_sunroof" -> car.sunroof(a.optString("action", "open"))
            "control_sunshade" -> car.sunshade(a.optString("action", "open"))
            "control_climate" -> car.climate(
                if (a.has("power")) a.optBoolean("power") else null,
                if (a.has("temperature")) a.optDouble("temperature") else null,
                if (a.has("fan_speed")) a.optInt("fan_speed") else null,
                if (a.has("ac")) a.optBoolean("ac") else null,
                if (a.has("auto")) a.optBoolean("auto") else null,
                if (a.has("recirculation")) a.optBoolean("recirculation") else null,
                a.optString("side", "all"))
            "control_seat" -> car.seat(a.optString("seat", "driver"), a.optString("mode", "heat"), a.optInt("level", 0))
            "steering_wheel_heat" -> car.steeringHeat(a.optBoolean("on", true))
            "set_media_volume" -> apps.volume(a.optInt("percent", 50))
            "open_app" -> apps.open(a.optString("name"))
            "close_app" -> apps.close(a.optString("name"))
            "go_home" -> apps.home()
            "search_youtube" -> apps.youtube(a.optString("query"))
            "search_maps" -> apps.maps(a.optString("query"))
            "get_vehicle_info" -> car.info()
            "end_conversation" -> { onEnd(); JSONObject().put("ok", true) }
            else -> JSONObject().put("ok", false).put("error", "unknown function $name")
        }
    } catch (e: Throwable) {
        JSONObject().put("ok", false).put("error", e.toString())
    }
}
