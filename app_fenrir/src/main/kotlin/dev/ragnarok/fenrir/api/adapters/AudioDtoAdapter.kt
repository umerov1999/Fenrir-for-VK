package dev.ragnarok.fenrir.api.adapters

import dev.ragnarok.fenrir.api.model.VKApiAudio
import dev.ragnarok.fenrir.nonNullNoEmpty
import dev.ragnarok.fenrir.orZero
import dev.ragnarok.fenrir.settings.Settings
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

class AudioDtoAdapter : AbsDtoAdapter<VKApiAudio>("VKApiAudio") {
    @Throws(Exception::class)
    override fun deserialize(
        json: JsonElement
    ): VKApiAudio {
        if (!checkObject(json)) {
            throw Exception("$TAG error parse object")
        }
        val dto = VKApiAudio()
        val root = json.jsonObject
        dto.id = optInt(root, "id")
        dto.owner_id = optLong(root, "owner_id")
        dto.artist = optString(root, "artist")
        dto.title = optString(root, "title")
        dto.duration = optInt(root, "duration")
        dto.url = optString(root, "url")
        dto.date = optLong(root, "date")
        dto.genre_id = optInt(root, "genre_id")
        dto.access_key = optString(root, "access_key")
        if (hasArray(root, "main_artists")) {
            val arr = root["main_artists"]?.jsonArray
            val main_artists: HashMap<String, String> = HashMap(arr?.size.orZero())
            for (i in arr.orEmpty()) {
                if (!checkObject(i)) {
                    continue
                }
                val artist = i.jsonObject
                val name = optString(artist, "name")
                val id = optString(artist, "id")
                if (id.nonNullNoEmpty() && name.nonNullNoEmpty()) {
                    main_artists[id] = name
                }
            }
            dto.main_artists = main_artists
        }
        if (hasObject(root, "album")) {
            var thmb = root["album"]?.jsonObject
            dto.album_id = optInt(thmb, "id")
            dto.album_owner_id = optLong(thmb, "owner_id")
            dto.album_access_key = optString(thmb, "access_key")
            dto.album_title = optString(thmb, "title")
            if (hasObject(thmb, "thumb")) {
                thmb = thmb["thumb"]?.jsonObject
                when {
                    thmb.has("photo_135") -> dto.thumb_image_little = optString(
                        thmb,
                        "photo_135"
                    )

                    thmb.has("photo_68") -> dto.thumb_image_little = optString(
                        thmb,
                        "photo_68"
                    )

                    thmb.has("photo_34") -> dto.thumb_image_little =
                        optString(thmb, "photo_34")
                }
                dto.thumb_image_very_big = optString(thmb, "photo_1200")
                if (thmb.has("photo_600")) {
                    dto.thumb_image_big = optString(thmb, "photo_600")
                    if (dto.thumb_image_very_big == null) dto.thumb_image_very_big =
                        optString(thmb, "photo_600")
                } else if (thmb.has("photo_300")) {
                    dto.thumb_image_big = optString(thmb, "photo_300")
                    if (dto.thumb_image_very_big == null) dto.thumb_image_very_big =
                        optString(thmb, "photo_300")
                }
            }
        }
        val supportFlac = Settings.get().main().isSupport_flac
        if (hasArray(root, "audio_streams")) {
            var hasMp3 = false
            val arr = root["audio_streams"]?.jsonArray
            for (i in arr.orEmpty()) {
                if (!checkObject(i)) {
                    continue
                }
                val stream = i.jsonObject
                val type = optString(stream, "type")
                val url = optString(stream, "url")
                if (supportFlac && type == "flac" && url.nonNullNoEmpty()) {
                    dto.url = url
                    dto.isHq = true
                    dto.streamType = "flac"
                    break
                } else if (type == "mp3" && url.nonNullNoEmpty()) {
                    dto.url = url
                    dto.streamType = "mp3"
                    hasMp3 = true
                } else if (!hasMp3 && type == "aac" && url.nonNullNoEmpty()) {
                    dto.url = url
                    dto.streamType = "aac"
                }
            }
        }
        return dto
    }

    companion object {
        private val TAG = AudioDtoAdapter::class.simpleName.orEmpty()
    }
}