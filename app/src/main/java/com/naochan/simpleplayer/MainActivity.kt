package com.naochan.simpleplayer

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

class MainActivity : ComponentActivity() {

    private data class Song(
        val title: String,
        val artist: String,
        val uri: Uri
    )

    private val songs = mutableListOf<Song>()
    private lateinit var titleView: TextView
    private lateinit var artistView: TextView
    private lateinit var statusView: TextView
    private lateinit var listView: ListView
    private lateinit var playButton: Button
    private lateinit var shuffleButton: Button
    private lateinit var repeatButton: Button

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var shuffleEnabled = false
    private var repeatEnabled = false

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) loadMusic()
            else statusView.text = "音楽ファイルへのアクセスが許可されていません"
        }

    private val controllerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            refreshControls()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            refreshCurrentSong()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            refreshControls()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createUi()
        connectPlaybackService()
        checkAudioPermission()
    }

    private fun createUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 24, 20, 16)
            setBackgroundColor(0xFF101018.toInt())
        }

        val heading = TextView(this).apply {
            text = "SIMPLE PLAYER"
            textSize = 23f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 18)
        }

        titleView = TextView(this).apply {
            text = "曲を選んでください"
            textSize = 20f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(4, 12, 4, 4)
        }

        artistView = TextView(this).apply {
            text = "端末内の音楽"
            textSize = 14f
            setTextColor(0xFFB9B9C8.toInt())
            gravity = Gravity.CENTER
            setPadding(4, 0, 4, 12)
        }

        statusView = TextView(this).apply {
            text = "再生サービスに接続中..."
            textSize = 12f
            setTextColor(0xFF8D8DA0.toInt())
            gravity = Gravity.CENTER
            setPadding(4, 4, 4, 8)
        }

        val controls = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }

        val previous = makeButton("前へ") { controller?.seekToPreviousMediaItem() }
        playButton = makeButton("再生") { togglePlayback() }
        val next = makeButton("次へ") { controller?.seekToNextMediaItem() }
        controls.addView(previous)
        controls.addView(playButton)
        controls.addView(next)

        val options = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }
        shuffleButton = makeButton("シャッフル OFF") {
            shuffleEnabled = !shuffleEnabled
            controller?.shuffleModeEnabled = shuffleEnabled
            shuffleButton.text = if (shuffleEnabled) "シャッフル ON" else "シャッフル OFF"
        }
        repeatButton = makeButton("リピート OFF") {
            repeatEnabled = !repeatEnabled
            controller?.repeatMode =
                if (repeatEnabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            repeatButton.text = if (repeatEnabled) "リピート ON" else "リピート OFF"
        }
        options.addView(shuffleButton)
        options.addView(repeatButton)

        listView = ListView(this).apply {
            dividerHeight = 1
            setBackgroundColor(0xFF171722.toInt())
            setOnItemClickListener { _, _, position, _ -> playSong(position) }
        }

        root.addView(heading)
        root.addView(titleView)
        root.addView(artistView)
        root.addView(statusView)
        root.addView(controls)
        root.addView(options)
        root.addView(
            listView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )
        setContentView(root)
    }

    private fun makeButton(label: String, action: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setOnClickListener { action() }
        }
    }

    private fun connectPlaybackService() {
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener({
            try {
                controller = future.get()
                controller?.addListener(controllerListener)
                controller?.shuffleModeEnabled = shuffleEnabled
                controller?.repeatMode =
                    if (repeatEnabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                statusView.text = "バックグラウンド再生対応"
                refreshControls()
            } catch (e: Exception) {
                statusView.text = "再生サービスに接続できません"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun checkAudioPermission() {
        val permission = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        if (ContextCompat.checkSelfPermission(this, permission) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            loadMusic()
        } else {
            permissionLauncher.launch(permission)
        }
    }

    private fun loadMusic() {
        songs.clear()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        try {
            contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor: Cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol) ?: "不明な曲"
                    val artist = cursor.getString(artistCol) ?: "不明なアーティスト"
                    val uri = Uri.withAppendedPath(collection, id.toString())
                    songs.add(Song(title, artist, uri))
                }
            }

            val adapter = ArrayAdapter(
                this,
                android.R.layout.simple_list_item_2,
                android.R.id.text1,
                songs.map { "${it.title}\n${it.artist}" }
            )
            listView.adapter = adapter
            statusView.text = "${songs.size} 曲を読み込みました"
        } catch (e: Exception) {
            statusView.text = "音楽の読み込みに失敗しました"
        }
    }

    private fun playSong(index: Int) {
        val player = controller ?: run {
            Toast.makeText(this, "再生サービスに接続中です", Toast.LENGTH_SHORT).show()
            return
        }
        if (index !in songs.indices) return

        val queue = songs.map { song ->
            MediaItem.Builder()
                .setUri(song.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(song.title)
                        .setArtist(song.artist)
                        .build()
                )
                .build()
        }

        player.setMediaItems(queue, index, 0L)
        player.prepare()
        player.play()
        refreshCurrentSong()
    }

    private fun togglePlayback() {
        val player = controller ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.mediaItemCount == 0 && songs.isNotEmpty()) {
                playSong(0)
            } else {
                player.play()
            }
        }
        refreshControls()
    }

    private fun refreshCurrentSong() {
        val player = controller ?: return
        val metadata = player.mediaMetadata
        titleView.text = metadata.title ?: "曲を選んでください"
        artistView.text = metadata.artist ?: "端末内の音楽"
        refreshControls()
    }

    private fun refreshControls() {
        val player = controller
        playButton.text = if (player?.isPlaying == true) "一時停止" else "再生"
    }

    override fun onDestroy() {
        controller?.removeListener(controllerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        super.onDestroy()
    }
}
