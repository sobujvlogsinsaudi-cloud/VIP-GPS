package com.example.ui.components

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.FleetVoiceNotifier
import kotlinx.coroutines.delay

internal val LOGIN_VIDEO_PLAYLIST = intArrayOf(
    R.raw.login_tea_garden
)

internal const val LOGIN_WELCOME_BANGLA_SPEECH =
    "VIP GPS এ আপনাকে স্বাগতম, VIP GPS হলো Global Track Security কোম্পানির একটি প্রতিষ্ঠান, ধন্যবাদ।"

private class LoginVideoPlaybackController {
    var mediaPlayer: MediaPlayer? = null
    var surface: Surface? = null
    var videoWidth: Int = 480
    var videoHeight: Int = 854
    var isPrepared: Boolean = false
    var isReleased: Boolean = false
    var currentPlaylistIndex: Int = 0
    var consecutiveErrors: Int = 0

    fun detachAndReleasePlayer(player: MediaPlayer?) {
        if (player == null) return
        if (mediaPlayer === player) {
            mediaPlayer = null
        }
        runCatching {
            player.setOnPreparedListener(null)
            player.setOnCompletionListener(null)
            player.setOnErrorListener(null)
            player.setOnVideoSizeChangedListener(null)
            player.setOnInfoListener(null)
            player.setSurface(null)
        }
        runCatching { player.release() }
    }

    fun release() {
        isReleased = true
        isPrepared = false
        val oldPlayer = mediaPlayer
        mediaPlayer = null
        detachAndReleasePlayer(oldPlayer)
        val oldSurface = surface
        surface = null
        runCatching { oldSurface?.release() }
    }
}

private fun applyCenterCropTransform(
    textureView: TextureView,
    videoWidth: Int,
    videoHeight: Int,
    viewWidth: Int,
    viewHeight: Int
) {
    if (videoWidth <= 0 || videoHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) return
    val viewRatio = viewWidth.toFloat() / viewHeight.toFloat()
    val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
    val scaleX: Float
    val scaleY: Float
    if (videoRatio > viewRatio) {
        scaleX = videoRatio / viewRatio
        scaleY = 1f
    } else {
        scaleX = 1f
        scaleY = viewRatio / videoRatio
    }
    val matrix = Matrix()
    // Slight 0.5% overfill eliminates 1px subpixel border artifacts on non-integer aspect ratios
    matrix.setScale(scaleX * 1.005f, scaleY * 1.005f, viewWidth / 2f, viewHeight / 2f)
    textureView.setTransform(matrix)
}

private fun startFreshPlaylistTrack(
    context: Context,
    textureView: TextureView,
    controller: LoginVideoPlaybackController,
    trackIndex: Int,
    onRenderingStarted: () -> Unit,
    onPlaybackFailed: () -> Unit
) {
    if (controller.isReleased) return
    val renderSurface = controller.surface
    if (renderSurface == null || !renderSurface.isValid) {
        textureView.post { if (!controller.isReleased) onPlaybackFailed() }
        return
    }

    val safeIndex = ((trackIndex % LOGIN_VIDEO_PLAYLIST.size) + LOGIN_VIDEO_PLAYLIST.size) %
        LOGIN_VIDEO_PLAYLIST.size
    controller.currentPlaylistIndex = safeIndex
    controller.isPrepared = false

    val previous = controller.mediaPlayer
    controller.mediaPlayer = null
    controller.detachAndReleasePlayer(previous)

    val player = runCatching { MediaPlayer() }.getOrNull()
    if (player == null) {
        textureView.post { if (!controller.isReleased) onPlaybackFailed() }
        return
    }
    controller.mediaPlayer = player

    runCatching {
        player.setSurface(renderSurface)
        context.resources.openRawResourceFd(LOGIN_VIDEO_PLAYLIST[safeIndex]).use { afd ->
            player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
        }
        player.isLooping = true
        player.setVolume(0f, 0f)
        player.setOnVideoSizeChangedListener { mp, vw, vh ->
            if (controller.isReleased || controller.mediaPlayer !== mp) return@setOnVideoSizeChangedListener
            if (vw > 0 && vh > 0) {
                controller.videoWidth = vw
                controller.videoHeight = vh
                textureView.post {
                    if (!controller.isReleased) {
                        applyCenterCropTransform(
                            textureView = textureView,
                            videoWidth = vw,
                            videoHeight = vh,
                            viewWidth = textureView.width,
                            viewHeight = textureView.height
                        )
                    }
                }
            }
        }
        player.setOnInfoListener { mp, what, _ ->
            if (!controller.isReleased &&
                controller.mediaPlayer === mp &&
                what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START
            ) {
                textureView.post {
                    if (!controller.isReleased && controller.mediaPlayer === mp) {
                        onRenderingStarted()
                    }
                }
            }
            false
        }
        player.setOnPreparedListener { preparedPlayer ->
            if (controller.isReleased || controller.mediaPlayer !== preparedPlayer ||
                controller.surface?.isValid != true
            ) {
                controller.detachAndReleasePlayer(preparedPlayer)
                return@setOnPreparedListener
            }
            controller.isPrepared = true
            controller.consecutiveErrors = 0
            textureView.post {
                if (!controller.isReleased && controller.mediaPlayer === preparedPlayer) {
                    applyCenterCropTransform(
                        textureView = textureView,
                        videoWidth = controller.videoWidth,
                        videoHeight = controller.videoHeight,
                        viewWidth = textureView.width,
                        viewHeight = textureView.height
                    )
                    runCatching {
                        preparedPlayer.isLooping = true
                        preparedPlayer.setVolume(0f, 0f)
                        preparedPlayer.start()
                        onRenderingStarted()
                    }.onFailure {
                        onPlaybackFailed()
                    }
                }
            }
        }
        player.setOnCompletionListener { completedPlayer ->
            if (controller.isReleased || controller.mediaPlayer !== completedPlayer) {
                return@setOnCompletionListener
            }
            // Fallback restart if a vendor decoder ignores isLooping = true
            if (!completedPlayer.isLooping) {
                runCatching {
                    completedPlayer.seekTo(0)
                    completedPlayer.start()
                }
            }
        }
        player.setOnErrorListener { erroredPlayer, _, _ ->
            if (controller.isReleased || controller.mediaPlayer !== erroredPlayer) {
                return@setOnErrorListener true
            }
            controller.isPrepared = false
            controller.consecutiveErrors += 1
            textureView.post {
                if (controller.isReleased) return@post
                if (controller.consecutiveErrors <= 1) {
                    startFreshPlaylistTrack(
                        context = context,
                        textureView = textureView,
                        controller = controller,
                        trackIndex = 0,
                        onRenderingStarted = onRenderingStarted,
                        onPlaybackFailed = onPlaybackFailed
                    )
                } else {
                    controller.detachAndReleasePlayer(erroredPlayer)
                    onPlaybackFailed()
                }
            }
            true
        }
        player.prepareAsync()
    }.onFailure {
        controller.isPrepared = false
        controller.consecutiveErrors += 1
        controller.detachAndReleasePlayer(player)
        textureView.post { onPlaybackFailed() }
        controller.release()
    }
}

/**
 * Full-screen muted MP4 backdrop for the Login screen playing the Tea Garden aerial video in a
 * seamless continuous loop while speaking the VIP GPS / Global Track Security Bangla welcome voice.
 */
@Composable
fun LoginVideoBackdrop(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isRobolectric = remember {
        Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val controller = remember { LoginVideoPlaybackController() }
    val welcomeVoiceNotifier = remember(context, isRobolectric) {
        if (isRobolectric) null else FleetVoiceNotifier(context).apply {
            setVoiceEnabled(true)
            setVoiceVolume(1.0f)
        }
    }
    var isVideoRendering by remember { mutableStateOf(false) }

    if (!isRobolectric) {
        LaunchedEffect(welcomeVoiceNotifier) {
            delay(350L)
            welcomeVoiceNotifier?.speak(
                text = LOGIN_WELCOME_BANGLA_SPEECH,
                preferBanglaVoice = true
            )
        }

        DisposableEffect(lifecycleOwner, controller, welcomeVoiceNotifier) {
            val observer = LifecycleEventObserver { _, event ->
                val mp = controller.mediaPlayer
                when (event) {
                    Lifecycle.Event.ON_RESUME -> {
                        if (mp != null && controller.isPrepared && !controller.isReleased) {
                            runCatching {
                                mp.setVolume(0f, 0f)
                                if (!mp.isPlaying) mp.start()
                            }
                        }
                    }

                    Lifecycle.Event.ON_PAUSE -> {
                        if (mp != null && controller.isPrepared && !controller.isReleased) {
                            runCatching { if (mp.isPlaying) mp.pause() }
                        }
                        welcomeVoiceNotifier?.stopSpeakingNow()
                    }

                    Lifecycle.Event.ON_STOP -> {
                        welcomeVoiceNotifier?.stopSpeakingNow()
                    }

                    Lifecycle.Event.ON_DESTROY -> {
                        controller.release()
                        welcomeVoiceNotifier?.shutdown()
                    }

                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                controller.release()
                welcomeVoiceNotifier?.shutdown()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF070A10))
            .testTag("login_video_backdrop")
    ) {
        if (!isRobolectric) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        isOpaque = true
                        addOnLayoutChangeListener { v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                            val newW = right - left
                            val newH = bottom - top
                            if (newW > 0 && newH > 0 &&
                                (newW != oldRight - oldLeft || newH != oldBottom - oldTop)
                            ) {
                                applyCenterCropTransform(
                                    textureView = v as TextureView,
                                    videoWidth = controller.videoWidth,
                                    videoHeight = controller.videoHeight,
                                    viewWidth = newW,
                                    viewHeight = newH
                                )
                            }
                        }
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(
                                surfaceTexture: SurfaceTexture,
                                width: Int,
                                height: Int
                            ) {
                                controller.release()
                                controller.isReleased = false
                                controller.consecutiveErrors = 0
                                val renderSurface = Surface(surfaceTexture)
                                controller.surface = renderSurface
                                applyCenterCropTransform(
                                    textureView = this@apply,
                                    videoWidth = controller.videoWidth,
                                    videoHeight = controller.videoHeight,
                                    viewWidth = width,
                                    viewHeight = height
                                )
                                startFreshPlaylistTrack(
                                    context = ctx,
                                    textureView = this@apply,
                                    controller = controller,
                                    trackIndex = controller.currentPlaylistIndex,
                                    onRenderingStarted = { isVideoRendering = true },
                                    onPlaybackFailed = { isVideoRendering = false }
                                )
                            }

                            override fun onSurfaceTextureSizeChanged(
                                surfaceTexture: SurfaceTexture,
                                width: Int,
                                height: Int
                            ) {
                                applyCenterCropTransform(
                                    textureView = this@apply,
                                    videoWidth = controller.videoWidth,
                                    videoHeight = controller.videoHeight,
                                    viewWidth = width,
                                    viewHeight = height
                                )
                            }

                            override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                                isVideoRendering = false
                                controller.release()
                                return true
                            }

                            override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("login_video_player")
            )
        }

        // Seamless opening frame from the opening video before first decoder frame arrives (and in Robolectric)
        if (!isVideoRendering || isRobolectric) {
            Image(
                painter = painterResource(id = R.drawable.img_login_night_city),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("login_video_poster")
            )
        }

        // Subtle atmospheric gradient scrim so the videos shine clearly while form inputs stay crisp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x44050810),
                            Color(0x18080B14),
                            Color(0x24080B14),
                            Color(0x6805080F)
                        )
                    )
                )
                .testTag("login_video_scrim")
        )
    }
}
