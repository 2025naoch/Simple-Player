package com.naochan.simpleplayer

import android.Manifest
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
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
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

class MainActivity : ComponentActivity() {

    private lateinit var player: ExoPlayer

    private lateinit var songList: ListView
    private lateinit var titleText: TextView
    private lateinit var artistText: TextView
    private lateinit var playButton: Button
    private lateinit var shuffleButton: Button
    private lateinit var repeatButton: Button

    private val songs = mutableListOf<Song>()

    private var currentIndex = -1
    private var shuffleEnabled = false
    private var repeatEnabled = false

    data class Song(
        val id: Long,
        val title: String,
        val artist: String,
        val uri: Uri
    )

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            if (granted) {
                loadMusic()
            } else {
                Toast.makeText(
                    this,
                    "音楽ファイルへのアクセスが必要です",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        player = ExoPlayer.Builder(this).build()

        player.addListener(object : Player.Listener {

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playButton.text =
                    if (isPlaying) "一時停止" else "再生"
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int
            ) {
                updateCurrentSong()
            }
        })

        createLayout()
        checkPermission()
    }

    private fun createLayout() {

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }

        val appTitle = TextView(this).apply {
            text = "Simple Player"
            textSize = 28f
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 20)
        }

        titleText = TextView(this).apply {
            text = "曲を選択してください"
            textSize = 20f
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 6)
        }

        artistText = TextView(this).apply {
            text = "アーティスト"
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 20)
        }

        songList = ListView(this)

        songList.onItemClickListener =
            android.widget.AdapterView.OnItemClickListener {
                    _, _, position, _ ->
                playSong(position)
            }

        val controlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val previousButton = Button(this).apply {
            text = "前へ"
            setOnClickListener {
                playPrevious()
            }
        }

        playButton = Button(this).apply {
            text = "再生"
            setOnClickListener {
                togglePlayback()
            }
        }

        val nextButton = Button(this).apply {
            text = "次へ"
            setOnClickListener {
                playNext()
            }
        }

        controlRow.addView(previousButton)
        controlRow.addView(playButton)
        controlRow.addView(nextButton)

        val optionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        shuffleButton = Button(this).apply {
            text = "シャッフル OFF"
            setOnClickListener {
                toggleShuffle()
            }
        }

        repeatButton = Button(this).apply {
            text = "リピート OFF"
            setOnClickListener {
                toggleRepeat()
            }
        }

        optionRow.addView(shuffleButton)
        optionRow.addView(repeatButton)

        root.addView(appTitle)
        root.addView(titleText)
        root.addView(artistText)
        root.addView(controlRow)
        root.addView(optionRow)

        root.addView(
            songList,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView(root)
    }

    private fun checkPermission() {

        val permission =
            if (Build.VERSION.SDK_INT >= 33) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }

        if (
            ContextCompat.checkSelfPermission(
                this,
                permission
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            loadMusic()
        } else {
            permissionLauncher.launch(permission)
        }
    }

    private fun loadMusic() {

        songs.clear()

        val collection =
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST
        )

        val selection =
            "${MediaStore.Audio.Media.IS_MUSIC} != 0"

        val sortOrder =
            "${MediaStore.Audio.Media.TITLE} ASC"

        var cursor: Cursor? = null

        try {

            cursor = contentResolver.query(
                collection,
                projection,
                selection,
                null,
                sortOrder
            )

            cursor?.use {

                val idColumn =
                    it.getColumnIndexOrThrow(
                        MediaStore.Audio.Media._ID
                    )

                val titleColumn =
                    it.getColumnIndexOrThrow(
                        MediaStore.Audio.Media.TITLE
                    )

                val artistColumn =
                    it.getColumnIndexOrThrow(
                        MediaStore.Audio.Media.ARTIST
                    )

                while (it.moveToNext()) {

                    val id = it.getLong(idColumn)

                    val title =
                        it.getString(titleColumn)
                            ?: "不明な曲"

                    val artist =
                        it.getString(artistColumn)
                            ?: "不明なアーティスト"

                    val uri = Uri.withAppendedPath(
                        collection,
                        id.toString()
                    )

                    songs.add(
                        Song(
                            id,
                            title,
                            artist,
                            uri
                        )
                    )
                }
            }

            updateSongList()

            Toast.makeText(
                this,
                "${songs.size} 曲を読み込みました",
                Toast.LENGTH_SHORT
            ).show()

        } catch (e: Exception) {

            Toast.makeText(
                this,
                "音楽の読み込みに失敗しました: ${e.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun updateSongList() {

        val items = songs.map {
            "${it.title}\n${it.artist}"
        }

        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1,
            items
        )

        songList.adapter = adapter

        if (songs.isEmpty()) {
            titleText.text = "音楽ファイルがありません"
        }
    }

    private fun playSong(index: Int) {

        if (index !in songs.indices) return

        currentIndex = index

        val song = songs[index]

        try {

            player.setMediaItem(
                MediaItem.fromUri(song.uri)
            )

            player.prepare()
            player.play()

            updateCurrentSong()

        } catch (e: Exception) {

            Toast.makeText(
                this,
                "再生できませんでした",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun updateCurrentSong() {

        val index = player.currentMediaItemIndex

        if (index in songs.indices) {

            currentIndex = index

            val song = songs[index]

            titleText.text = song.title
            artistText.text = song.artist
        }

        playButton.text =
            if (player.isPlaying) "一時停止" else "再生"
    }

    private fun togglePlayback() {

        if (songs.isEmpty()) {
            Toast.makeText(
                this,
                "音楽ファイルがありません",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        if (player.isPlaying) {

            player.pause()

        } else {

            if (currentIndex == -1) {
                playSong(0)
            } else {
                player.play()
            }
        }

        playButton.text =
            if (player.isPlaying) "一時停止" else "再生"
    }

    private fun playNext() {

        if (songs.isEmpty()) return

        if (shuffleEnabled) {
            val nextIndex = songs.indices.random()
            playSong(nextIndex)
        } else {
            val nextIndex =
                (currentIndex + 1) % songs.size

            playSong(nextIndex)
        }
    }

    private fun playPrevious() {

        if (songs.isEmpty()) return

        val previousIndex =
            if (currentIndex <= 0) {
                songs.size - 1
            } else {
                currentIndex - 1
            }

        playSong(previousIndex)
    }

    private fun toggleShuffle() {

        shuffleEnabled = !shuffleEnabled

        player.shuffleModeEnabled = shuffleEnabled

        shuffleButton.text =
            if (shuffleEnabled) {
                "シャッフル ON"
            } else {
                "シャッフル OFF"
            }
    }

    private fun toggleRepeat() {

        repeatEnabled = !repeatEnabled

        player.repeatMode =
            if (repeatEnabled) {
                Player.REPEAT_MODE_ONE
            } else {
                Player.REPEAT_MODE_OFF
            }

        repeatButton.text =
            if (repeatEnabled) {
                "リピート ON"
            } else {
                "リピート OFF"
            }
    }

    override fun onDestroy() {

        player.release()

        super.onDestroy()
    }
}
