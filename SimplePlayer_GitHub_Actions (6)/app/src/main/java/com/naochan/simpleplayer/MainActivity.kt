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
import android.view.View
import android.widget.*
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

data class Song(val title: String, val artist: String, val uri: Uri)

class MainActivity : ComponentActivity() {
    private val songs = mutableListOf<Song>()
    private lateinit var listView: ListView
    private lateinit var nowPlaying: TextView
    private lateinit var controllerFuture: ListenableFuture<MediaController>
    private var mediaController: MediaController? = null
    private var currentIndex = -1
    private val requestCode = 410

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(18, 18, 18)
        window.navigationBarColor = Color.rgb(18, 18, 18)
        buildUi()
        if (hasAudioPermission()) loadSongs() else requestAudioPermission()
        connectPlayback()
    }

    private fun buildUi() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 24, 20, 16)
            setBackgroundColor(Color.rgb(18, 18, 18))
        }
        val title = TextView(this).apply {
            text = "Simple Player"
            textSize = 27f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 14)
        }
        nowPlaying = TextView(this).apply {
            text = "曲を選択してください"
            textSize = 14f
            setTextColor(Color.LTGRAY)
            setPadding(0, 4, 0, 12)
        }
        listView = ListView(this).apply {
            divider = android.graphics.drawable.ColorDrawable(Color.DKGRAY)
            dividerHeight = 1
            setBackgroundColor(Color.rgb(18, 18, 18))
        }
        listView.setOnItemClickListener { _, _, position, _ -> playSong(position) }

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun button(label: String, action: () -> Unit): Button =
            Button(this).apply { text = label; setOnClickListener { action() } }

        controls.addView(button("⏮") { mediaController?.seekToPreviousMediaItem() })
        controls.addView(button("▶ / ❚❚") {
            mediaController?.let { if (it.isPlaying) it.pause() else it.play() }
        })
        controls.addView(button("⏭") { mediaController?.seekToNextMediaItem() })

        layout.addView(title)
        layout.addView(nowPlaying)
        layout.addView(listView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        layout.addView(controls)
        setContentView(layout)
    }

    private fun connectPlayback() {
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()
        controllerFuture.addListener({
            try {
                mediaController = controllerFuture.get()
            } catch (_: Exception) {
                Toast.makeText(this, "プレイヤーを起動できませんでした", Toast.LENGTH_SHORT).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun hasAudioPermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= 33)
            Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestAudioPermission() {
        val permission = if (Build.VERSION.SDK_INT >= 33)
            Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        ActivityCompat.requestPermissions(this, arrayOf(permission), requestCode)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == this.requestCode && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            loadSongs()
        } else {
            Toast.makeText(this, "音楽ファイルへのアクセスを許可してください", Toast.LENGTH_LONG).show()
        }
    }

    private fun loadSongs() {
        songs.clear()
        val collection = if (Build.VERSION.SDK_INT >= 29)
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        val cursor: Cursor? = contentResolver.query(collection, projection, selection, null, sortOrder)
        cursor?.use {
            val idCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            while (it.moveToNext()) {
                val id = it.getLong(idCol)
                val name = it.getString(titleCol) ?: "タイトル不明"
                val artist = it.getString(artistCol) ?: "アーティスト不明"
                val uri = Uri.withAppendedPath(collection, id.toString())
                songs.add(Song(name, artist, uri))
            }
        }
        val adapter = object : ArrayAdapter<Song>(this, android.R.layout.simple_list_item_2, android.R.id.text1, songs) {
            override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                val row = super.getView(position, convertView, parent)
                val primary = row.findViewById<TextView>(android.R.id.text1)
                val secondary = row.findViewById<TextView>(android.R.id.text2)
                primary.setTextColor(Color.WHITE)
                secondary.setTextColor(Color.LTGRAY)
                primary.text = songs[position].title
                secondary.text = songs[position].artist
                row.setBackgroundColor(Color.rgb(18, 18, 18))
                return row
            }
        }
        listView.adapter = adapter
        if (songs.isEmpty()) nowPlaying.text = "端末内に音楽ファイルが見つかりません"
    }

    private fun playSong(index: Int) {
        val player = mediaController ?: run {
            Toast.makeText(this, "プレイヤーを準備中です。少し待ってください", Toast.LENGTH_SHORT).show()
            return
        }
        if (index !in songs.indices) return
        currentIndex = index
        val items = songs.map { MediaItem.fromUri(it.uri) }
        player.setMediaItems(items, index, 0L)
        player.prepare()
        player.play()
        nowPlaying.text = "再生中：${songs[index].title}"
    }

    override fun onDestroy() {
        MediaController.releaseFuture(controllerFuture)
        mediaController = null
        super.onDestroy()
    }
}
