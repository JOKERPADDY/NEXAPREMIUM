package com.nexapremium.data.api.model

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.annotations.JsonAdapter
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import java.lang.reflect.Type

@JsonAdapter(CaptionResponseDeserializer::class)
data class CaptionResponseDto(
    @SerializedName("code") val code: Int? = null,
    @SerializedName("message") val message: String? = null,
    @SerializedName("data") val data: List<CaptionItemDto>? = emptyList()
)

data class CaptionItemDto(
    @SerializedName("caption_id") val captionId: String? = null,
    @SerializedName("language") val language: String? = null,
    @SerializedName("label") val label: String? = null,
    @SerializedName("url") val url: String? = null,
    @SerializedName("format") val format: String? = "srt",
    @SerializedName("request_headers") val requestHeaders: Map<String, String>? = emptyMap()
)

class CaptionResponseDeserializer : JsonDeserializer<CaptionResponseDto> {
    override fun deserialize(
        json: JsonElement,
        typeOfT: Type,
        context: JsonDeserializationContext
    ): CaptionResponseDto {
        return try {
            if (json.isJsonArray) {
                val listType = object : TypeToken<List<CaptionItemDto>>() {}.type
                val items: List<CaptionItemDto> = context.deserialize(json, listType)
                CaptionResponseDto(code = 200, message = "OK", data = items)
            } else if (json.isJsonObject) {
                val obj = json.asJsonObject
                val code = if (obj.has("code") && !obj.get("code").isJsonNull) obj.get("code").asInt else 200
                val message = if (obj.has("message") && !obj.get("message").isJsonNull) obj.get("message").asString else "OK"
                val dataElem = obj.get("data")
                val items: List<CaptionItemDto> = if (dataElem != null && dataElem.isJsonArray) {
                    val listType = object : TypeToken<List<CaptionItemDto>>() {}.type
                    context.deserialize(dataElem, listType)
                } else emptyList()
                CaptionResponseDto(code = code, message = message, data = items)
            } else {
                CaptionResponseDto()
            }
        } catch (e: Exception) {
            CaptionResponseDto()
        }
    }
}
