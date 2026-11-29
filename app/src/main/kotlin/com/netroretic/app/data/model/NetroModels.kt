package com.netroretic.app.data.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.jsonPrimitive

enum class NetroApiVersion(val label: String, val pathSegment: String) {
    V1("API v1 (Serial Number)", "v1"),
    V2("API v2 (API Key)", "v2");

    val baseUrl: String
        get() = "https://api.netrohome.com/npa/$pathSegment/"

    companion object {
        fun fromName(name: String?): NetroApiVersion =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: V1
    }
}

/**
 * Handles Netro IDs that are integers in API v1 (e.g. 585469147) and strings in API v2.
 */
object FlexibleIdSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleId", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String {
        val jsonDecoder = decoder as? JsonDecoder
            ?: return decoder.decodeString()
        return jsonDecoder.decodeJsonElement().jsonPrimitive.content
    }

    override fun serialize(encoder: Encoder, value: String) {
        encoder.encodeString(value)
    }
}

@Serializable
data class NetroResponse<T>(
    val status: String = "",
    val meta: NetroMeta? = null,
    val data: T? = null,
    val errors: List<NetroApiError> = emptyList()
) {
    val isOk: Boolean get() = status.equals("OK", ignoreCase = true)
}

@Serializable
data class NetroMeta(
    val time: String = "",
    val tid: String = "",
    val version: String = "",
    @SerialName("token_limit") val tokenLimit: Int = 2000,
    @SerialName("token_remaining") val tokenRemaining: Int = 2000,
    @SerialName("last_active") val lastActive: String = "",
    @SerialName("token_reset") val tokenReset: String = ""
)

@Serializable
data class NetroApiError(
    val code: Int = -1,
    val message: String = "Unknown API error"
)

@Serializable
data class InfoData(
    val device: NetroDevice? = null
)

@Serializable
data class NetroDevice(
    val name: String = "Netro Sprite",
    val serial: String = "",
    @SerialName("zone_num") val zoneNum: Int = 0,
    val status: String = "UNKNOWN",
    val version: String = "",
    @SerialName("sw_version") val swVersion: String = "",
    @SerialName("last_active") val lastActive: String = "",
    val zones: List<NetroZone> = emptyList()
) {
    val isWatering: Boolean get() = status.equals("WATERING", ignoreCase = true)
    val isStandby: Boolean get() = status.equals("STANDBY", ignoreCase = true)
    val isOnline: Boolean get() = status.equals("ONLINE", ignoreCase = true) || isWatering
    val isOffline: Boolean get() = status.equals("OFFLINE", ignoreCase = true)
}

@Serializable
data class NetroZone(
    val name: String = "",
    val ith: Int = 0,
    val enabled: Boolean = true,
    val smart: String = "SMART"
)

@Serializable
data class SchedulesData(
    val schedules: List<NetroSchedule> = emptyList()
)

@Serializable
data class NetroSchedule(
    @Serializable(with = FlexibleIdSerializer::class)
    val id: String = "",
    val zone: Int = 0,
    @SerialName("start_time") val startTime: String = "",
    @SerialName("end_time") val endTime: String = "",
    @SerialName("local_date") val localDate: String = "",
    @SerialName("local_start_time") val localStartTime: String = "",
    @SerialName("local_end_time") val localEndTime: String = "",
    val source: String = "",
    val status: String = ""
) {
    val isExecuting: Boolean get() = status.equals("EXECUTING", ignoreCase = true)
    val isUpcoming: Boolean get() = status.equals("VALID", ignoreCase = true)
    val isExecuted: Boolean get() = status.equals("EXECUTED", ignoreCase = true)
}

@Serializable
data class MoisturesData(
    val moistures: List<NetroMoisture> = emptyList()
)

@Serializable
data class NetroMoisture(
    @Serializable(with = FlexibleIdSerializer::class)
    val id: String = "",
    val zone: Int = 0,
    val date: String = "",
    val moisture: Int = 0
)

@Serializable
data class EmptyData(
    val ok: Boolean = true
)

@Serializable
data class QuickPreset(
    val id: String,
    val name: String,
    val zoneIds: List<Int>,
    val durationMinutes: Int
)

enum class WeatherCondition(val code: Int, val label: String) {
    CLEAR(0, "Clear"),
    CLOUDY(1, "Cloudy"),
    RAIN(2, "Rain"),
    SNOW(3, "Snow"),
    WIND(4, "Windy")
}

class NetroException(
    message: String,
    val code: Int? = null,
    cause: Throwable? = null
) : Exception(message, cause)

data class ControllerSnapshot(
    val device: NetroDevice,
    val schedules: List<NetroSchedule>,
    val moistures: List<NetroMoisture>,
    val meta: NetroMeta?,
    val schedulesError: String? = null,
    val moisturesError: String? = null,
    val fetchedAtMillis: Long = System.currentTimeMillis()
)
