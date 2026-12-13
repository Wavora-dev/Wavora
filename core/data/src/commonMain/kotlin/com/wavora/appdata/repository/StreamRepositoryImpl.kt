package com.wavora.appdata.repository

import com.wavora.common.MERGING_DATA_TYPE
import com.wavora.common.QUALITY
import com.wavora.common.VIDEO_QUALITY
import com.wavora.appdata.db.datasource.LocalDataSource
import com.wavora.appdata.mapping.toSponsorSkipSegments
import com.wavora.appdata.mapping.toTrack
import com.wavora.domain.model.entities.NewFormatEntity
import com.wavora.domain.model.model.browse.album.Track
import com.wavora.domain.model.model.mediaService.SponsorSkipSegments
import com.wavora.domain.extension.isBefore
import com.wavora.domain.extension.now
import com.wavora.domain.extension.plusSeconds
import com.wavora.domain.manager.DataStoreManager
import com.wavora.domain.repository.StreamRepository
import com.wavora.domain.utils.Resource
import com.wavora.scraper.YouTube
import com.wavora.scraper.models.MediaType
import com.wavora.scraper.models.response.PlayerResponse
import com.wavora.logger.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Upper bound for the optional Tidal (AutoMix) metadata lookup in the playback path. */
private const val TIDAL_LOOKUP_TIMEOUT_MS = 5_000L

internal class StreamRepositoryImpl(
    private val localDataSource: LocalDataSource,
    private val youTube: YouTube,
) : StreamRepository {
    override suspend fun insertNewFormat(newFormat: NewFormatEntity) =
        withContext(Dispatchers.IO) {
            localDataSource.insertNewFormat(newFormat)
        }

    override fun getNewFormat(videoId: String): Flow<NewFormatEntity?> = flow { emit(localDataSource.getNewFormat(videoId)) }.flowOn(Dispatchers.IO)

    override suspend fun getFormatFlow(videoId: String) = localDataSource.getNewFormatAsFlow(videoId)

    override suspend fun updateFormat(videoId: String) {
        localDataSource.getNewFormat(videoId)?.let { oldFormat ->
            Logger.w("Stream", "oldFormatExpired: ${oldFormat.expiredTime}")
            Logger.w("Stream", "now: ${now()}")
            Logger.w("Stream", "isExpired: ${oldFormat.expiredTime.isBefore(now())}")
            if (oldFormat.expiredTime.isBefore(now())) {
                youTube
                    .player(videoId)
                    .onSuccess { triple ->
                        val response = triple.second
                        // FIX: antes se extendía expiredTime pero se conservaban las URLs
                        // VIEJAS (ya vencidas): la entrada quedaba marcada como válida ~6 h
                        // con una URL muerta, y cada reproducción/reconexión pagaba un 403
                        // (o, sin el HEAD, fallaba). Ahora se renuevan las URLs por itag;
                        // si no se puede renovar el audio, no se extiende la validez y el
                        // resolver hace una extracción completa como corresponde.
                        val allFormats =
                            response.streamingData?.formats.orEmpty() +
                                response.streamingData?.adaptiveFormats.orEmpty()

                        fun freshUrlFor(oldUrl: String?): String? {
                            val itag =
                                oldUrl
                                    ?.let { Regex("[?&]itag=(\\d+)").find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }
                                    ?: return null
                            return allFormats.firstOrNull { it.itag == itag && !it.url.isNullOrEmpty() }?.url
                        }
                        val freshAudioUrl = freshUrlFor(oldFormat.audioUrl)
                        if (oldFormat.audioUrl != null && freshAudioUrl == null) {
                            Logger.w("UpdateFormat", "Could not refresh URL for $videoId; leaving it expired")
                            return@onSuccess
                        }
                        localDataSource.updateNewFormat(
                            oldFormat.copy(
                                audioUrl = freshAudioUrl ?: oldFormat.audioUrl,
                                videoUrl = freshUrlFor(oldFormat.videoUrl),
                                expiredTime = now().plusSeconds(response.streamingData?.expiresInSeconds?.toLong() ?: 0L),
                                playbackTrackingVideostatsPlaybackUrl =
                                    response.playbackTracking?.videostatsPlaybackUrl?.baseUrl?.replace(
                                        "https://s.youtube.com",
                                        "https://music.youtube.com",
                                    ),
                                playbackTrackingAtrUrl =
                                    response.playbackTracking?.atrUrl?.baseUrl?.replace(
                                        "https://s.youtube.com",
                                        "https://music.youtube.com",
                                    ),
                                playbackTrackingVideostatsWatchtimeUrl =
                                    response.playbackTracking?.videostatsWatchtimeUrl?.baseUrl?.replace(
                                        "https://s.youtube.com",
                                        "https://music.youtube.com",
                                    ),
                                cpn = triple.first,
                            ),
                        )
                        Logger.w("UpdateFormat", "Updated format for $videoId")
                    }.onFailure { throwable ->
                        Logger.e("UpdateFormat", "Error: ${throwable.message}")
                    }
            }
        }
    }

    override fun getStream(
        dataStoreManager: DataStoreManager,
        videoId: String,
        isDownloading: Boolean,
        isVideo: Boolean,
        muxed: Boolean,
    ): Flow<String?> =
        flow {
            val itag =
                if (isDownloading) {
                    QUALITY.itags.getOrNull(QUALITY.items.indexOf(dataStoreManager.downloadQuality.first()))
                } else {
                    QUALITY.itags.getOrNull(QUALITY.items.indexOf(dataStoreManager.quality.first()))
                }
            val videoItag =
                if (!muxed) {
                    VIDEO_QUALITY.itags.getOrNull(
                        VIDEO_QUALITY.items.indexOf(
                            if (isDownloading) {
                                dataStoreManager.videoDownloadQuality.first()
                            } else {
                                dataStoreManager.videoQuality.first()
                            },
                        ),
                    )
                        ?: 134
                } else {
                    18
                }
            // 134, 136, 137
            youTube
                .player(videoId, noLogIn = muxed)
                .onSuccess { data ->
                    val response = data.second
                    if (data.third == MediaType.Song) {
                        Logger.w(
                            "Stream",
                            "response: is SONG",
                        )
                    } else {
                        Logger.w("Stream", "response: is VIDEO")
                    }
                    Logger.w(
                        "Stream",
                        response.streamingData
                            ?.formats
                            ?.map { it.itag }
                            .toString() + " " +
                            response.streamingData
                                ?.adaptiveFormats
                                ?.map { it.itag }
                                .toString(),
                    )
                    val formatList = mutableListOf<PlayerResponse.StreamingData.Format>()
                    formatList.addAll(
                        response.streamingData?.formats?.filter { it.url.isNullOrEmpty().not() } ?: emptyList(),
                    )
                    formatList.addAll(
                        response.streamingData?.adaptiveFormats?.filter { it.url.isNullOrEmpty().not() }
                            ?: emptyList(),
                    )
                    Logger.w("Stream", "Get stream for video $isVideo")
                    val videoFormat =
                        formatList.find { it.itag == videoItag }
                            ?: formatList.find { it.itag == 136 }
                            ?: formatList.find { it.itag == 134 }
                            ?: formatList.find { !it.isAudio && it.url.isNullOrEmpty().not() }
                    val audioFormat =
                        formatList.find { it.itag == itag } ?: if (itag == 774) {
                            formatList.find { it.itag == 141 }
                        } else {
                            formatList.find { it.isAudio && it.url.isNullOrEmpty().not() }
                        }
                    var format =
                        if (isVideo) {
                            videoFormat
                        } else {
                            audioFormat
                        }
                    if (format == null) {
                        format = formatList.lastOrNull { it.url.isNullOrEmpty().not() }
                    }
                    if (muxed) {
                        format = formatList
                            .filter {
                                val url = it.url
                                url != null && youTube.isManifestUrl(url)
                            }.maxByOrNull { it.width ?: 0 } ?: formatList.find { it.itag == videoItag }
                    }
                    Logger.w("Stream", "Selected hls ${response.streamingData?.hlsManifestUrl}")
                    Logger.w("Stream", "format: $format")
                    Logger.d("Stream", "expireInSeconds ${response.streamingData?.expiresInSeconds}")
                    Logger.w("Stream", "expired at ${now().plusSeconds(response.streamingData?.expiresInSeconds?.toLong() ?: 0L)}")
                    val durationSecond = response.videoDetails?.lengthSeconds?.toIntOrNull()
                    // AutoMix metadata from Tidal. What an earlier lookup found is kept: it is never asked
                    // for again and never wiped by a failed lookup (a 429 used to do that on every
                    // re-resolution). Asked only while AutoMix (crossfade on Auto) is on, the one
                    // feature that uses it, so Tidal can never delay a normal playback.
                    val stored = if (isVideo) null else localDataSource.getNewFormat(videoId)
                    var tidalBpm: Int? = stored?.bpm
                    var tidalMusicKey: String? = stored?.musicKey
                    var tidalKeyScale: String? = stored?.keyScale
                    val autoMixOn =
                        dataStoreManager.crossfadeEnabled.first() == DataStoreManager.TRUE &&
                            dataStoreManager.crossfadeDuration.first() == DataStoreManager.CROSSFADE_DURATION_AUTO
                    if (tidalBpm == null && autoMixOn && !isVideo && durationSecond != null && data.third == MediaType.Song) {
                        val title = response.videoDetails?.title ?: ""
                        val author = response.videoDetails?.author ?: ""
                        val q =
                            "$title $author"
                                .replace(
                                    Regex("\\((feat\\.|ft.|cùng với|con|mukana|com|avec|合作音乐人: ) "),
                                    " ",
                                ).replace(
                                    Regex("( và | & | и | e | und |, |和| dan)"),
                                    " ",
                                ).replace("  ", " ")
                                .replace(Regex("([()])"), "")
                                .replace(".", " ")
                                .replace("  ", " ")
                        Logger.d("Stream", "Search Tidal metadata for: $q")
                        // Hard cap: a slow or unreachable Tidal must never hold up the stream URL.
                        val lookup = withTimeoutOrNull(TIDAL_LOOKUP_TIMEOUT_MS) { youTube.searchTidalMetadata(q, durationSecond) }
                        if (lookup == null) {
                            Logger.w("Stream", "Tidal metadata lookup timed out; continuing without it")
                        } else {
                            lookup
                                .onSuccess { metadata ->
                                    Logger.d("Stream", "Tidal metadata: $metadata")
                                    tidalBpm = metadata.bpm
                                    tidalMusicKey = metadata.musicKey
                                    tidalKeyScale = metadata.keyScale
                                }.onFailure {
                                    Logger.e("Stream", "Tidal metadata error: ${it.message}", it)
                                }
                        }
                    }
                    insertNewFormat(
                        NewFormatEntity(
                            videoId = if (VIDEO_QUALITY.itags.contains(format?.itag)) "${MERGING_DATA_TYPE.VIDEO}$videoId" else videoId,
                            itag = format?.itag ?: itag ?: 141,
                            mimeType =
                                Regex("""([^;]+);\s*codecs=["']([^"']+)["']""")
                                    .find(
                                        format?.mimeType ?: "",
                                    )?.groupValues
                                    ?.getOrNull(1) ?: format?.mimeType ?: "",
                            codecs =
                                Regex("""([^;]+);\s*codecs=["']([^"']+)["']""")
                                    .find(
                                        format?.mimeType ?: "",
                                    )?.groupValues
                                    ?.getOrNull(2) ?: format?.mimeType ?: "",
                            bitrate = format?.bitrate,
                            sampleRate = format?.audioSampleRate,
                            contentLength = format?.contentLength,
                            loudnessDb =
                                response.playerConfig
                                    ?.audioConfig
                                    ?.loudnessDb
                                    ?.toFloat(),
                            lengthSeconds = response.videoDetails?.lengthSeconds?.toInt(),
                            playbackTrackingVideostatsPlaybackUrl =
                                response.playbackTracking?.videostatsPlaybackUrl?.baseUrl?.replace(
                                    "https://s.youtube.com",
                                    "https://music.youtube.com",
                                ),
                            playbackTrackingAtrUrl =
                                response.playbackTracking?.atrUrl?.baseUrl?.replace(
                                    "https://s.youtube.com",
                                    "https://music.youtube.com",
                                ),
                            playbackTrackingVideostatsWatchtimeUrl =
                                response.playbackTracking?.videostatsWatchtimeUrl?.baseUrl?.replace(
                                    "https://s.youtube.com",
                                    "https://music.youtube.com",
                                ),
                            cpn = data.first,
                            expiredTime = now().plusSeconds(response.streamingData?.expiresInSeconds?.toLong() ?: 0L),
                            audioUrl = if (muxed) response.streamingData?.hlsManifestUrl else format?.url,
                            videoUrl = if (muxed) response.streamingData?.hlsManifestUrl else videoFormat?.url,
                            bpm = tidalBpm,
                            musicKey = tidalMusicKey,
                            keyScale = tidalKeyScale,
                        ),
                    )
                    if (data.first != null) {
                        emit(
                            if (muxed) {
                                response.streamingData?.hlsManifestUrl
                            } else {
                                format?.url?.let { url ->
                                    if (youTube.isManifestUrl(url)) {
                                        url.plus("&cpn=${data.first}")
                                    } else {
                                        // FIX: antes, sin contentLength se inventaba `range=0-10000000`: todo
                                        // lo que pasara de 10 MB (descargas largas, video)
                                        // quedaba truncado. Solo se fija el rango si se
                                        // conoce el tamaño real.
                                        url.plus("&cpn=${data.first}") + (format.contentLength?.let { "&range=0-$it" } ?: "")
                                    }
                                }
                            },
                        )
                    } else {
                        emit(
                            if (muxed) {
                                response.streamingData?.hlsManifestUrl
                            } else {
                                format?.url?.let { url ->
                                    if (youTube.isManifestUrl(url)) {
                                        url
                                    } else {
                                        url + (format.contentLength?.let { "&range=0-$it" } ?: "")
                                    }
                                }
                            },
                        )
                    }
                }.onFailure {
                    it.printStackTrace()
                    Logger.e("Stream", "Error: ${it.message}")
                    emit(null)
                }
        }.flowOn(Dispatchers.IO)

    override fun initPlayback(
        playback: String,
        atr: String,
        watchTime: String,
        cpn: String,
        playlistId: String?,
    ): Flow<Pair<Int, Float>> =
        flow {
            youTube
                .initPlayback(playback, atr, watchTime, cpn, playlistId)
                .onSuccess { response ->
                    emit(response)
                }.onFailure {
                    Logger.e("InitPlayback", "Error: ${it.message}")
                    emit(Pair(0, 0f))
                }
        }.flowOn(Dispatchers.IO)

    override fun updateWatchTimeFull(
        watchTime: String,
        cpn: String,
        playlistId: String?,
    ): Flow<Int> =
        flow {
            runCatching {
                youTube
                    .updateWatchTimeFull(watchTime, cpn, playlistId)
                    .onSuccess { response ->
                        emit(response)
                    }.onFailure {
                        it.printStackTrace()
                        emit(0)
                    }
            }
        }.flowOn(Dispatchers.IO)

    override fun updateWatchTime(
        playbackTrackingVideostatsWatchtimeUrl: String,
        watchTimeList: ArrayList<Float>,
        cpn: String,
        playlistId: String?,
    ): Flow<Int> =
        flow {
            runCatching {
                youTube
                    .updateWatchTime(
                        playbackTrackingVideostatsWatchtimeUrl,
                        watchTimeList,
                        cpn,
                        playlistId,
                    ).onSuccess { response ->
                        emit(response)
                    }.onFailure {
                        it.printStackTrace()
                        emit(0)
                    }
            }
        }.flowOn(Dispatchers.IO)

    override fun getSkipSegments(videoId: String): Flow<Resource<List<SponsorSkipSegments>>> =
        flow {
            youTube
                .getSkipSegments(videoId)
                .onSuccess { data ->
                    emit(Resource.Success(data.map { it.toSponsorSkipSegments() }))
                }.onFailure {
                    emit(Resource.Error(it.message ?: "Unknown error"))
                }
        }.flowOn(Dispatchers.IO)

    override fun getFullMetadata(videoId: String): Flow<Resource<Track>> =
        flow {
            Logger.w("getFullMetadata", "videoId: $videoId")
            youTube
                .getFullMetadata(videoId)
                .onSuccess {
                    emit(Resource.Success(it.toTrack()))
                }.onFailure {
                    Logger.e("getFullMetadata", "Error: ${it.message}")
                    emit(Resource.Error(it.message ?: "Unknown error"))
                }
        }.flowOn(Dispatchers.IO)

    override fun is403Url(url: String) = flow { emit(youTube.is403Url(url)) }.flowOn(Dispatchers.IO)

    override suspend fun invalidateFormat(videoId: String) {
        withContext(Dispatchers.IO) {
            localDataSource.getNewFormat(videoId)?.let { format ->
                Logger.d("Stream", "Invalidating cached format for $videoId")
                localDataSource.updateNewFormat(
                    format.copy(expiredTime = now().plusSeconds(-1)),
                )
            }
        }
    }
}