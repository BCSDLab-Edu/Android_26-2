package com.example.week8

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

data class Song(
    val title: String,
    val artist: String,
    val durationMs: Long
)

class MainActivity : ComponentActivity() {

    private val grantedState = mutableStateOf(false)
    private val refreshState = mutableStateOf(0)

    // Android 13(API 33)부터는 READ_MEDIA_AUDIO, 그 이전은 READ_EXTERNAL_STORAGE
    private val audioPermission: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        grantedState.value = hasPermission()
        setContent { MusicApp() }
    }

    override fun onResume() {
        super.onResume()
        // 설정 화면에서 권한을 허용하고 돌아온 경우
        if (hasPermission()) {
            grantedState.value = true
            getSharedPreferences("permission_prefs", MODE_PRIVATE)
                .edit().putInt("denial_count", 0).apply()
        }
        // 음악 파일을 새로 넣고 돌아온 경우에도 목록을 다시 불러온다.
        refreshState.value += 1
        // 새로 복사된 파일은 MediaStore에 아직 등록되지 않았을 수 있어
        // 스캔을 요청하고, 등록이 끝나면 목록을 다시 불러온다.
        if (hasPermission()) {
            MediaScannerConnection.scanFile(
                this,
                arrayOf(
                    "/sdcard/Download/test-song.mp3",
                    "/sdcard/Music/test-song.mp3"
                ),
                arrayOf("audio/mpeg", "audio/mpeg")
            ) { _, uri ->
                if (uri != null) refreshState.value += 1
            }
        }
    }

    private fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, audioPermission) ==
            PackageManager.PERMISSION_GRANTED

    @Composable
    private fun MusicApp() {
        val context = LocalContext.current
        val prefs = remember {
            context.getSharedPreferences("permission_prefs", MODE_PRIVATE)
        }
        var denialCount by remember {
            mutableStateOf(prefs.getInt("denial_count", 0))
        }
        val granted = grantedState.value
        val refresh = refreshState.value
        var songs by remember { mutableStateOf<List<Song>>(emptyList()) }

        val launcher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isGranted ->
            if (isGranted) {
                denialCount = 0
                prefs.edit().putInt("denial_count", 0).apply()
                grantedState.value = true
            } else {
                denialCount += 1
                prefs.edit().putInt("denial_count", denialCount).apply()
            }
        }

        // 앱을 처음 켤 때만 1차 권한 요청.
        // 거부한 뒤에는 자동 요청하지 않고, 버튼을 눌렀을 때 다시 요청한다.
        LaunchedEffect(Unit) {
            if (!granted && denialCount == 0) {
                launcher.launch(audioPermission)
            }
        }

        LaunchedEffect(granted, refresh) {
            if (granted) songs = loadSongs()
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // 상단 바
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(Color(0xFF6200EE))
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicText(
                    text = "My Application",
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }

            when {
                granted && songs.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = "기기에 음악 파일이 없습니다.",
                            style = TextStyle(fontSize = 16.sp, color = Color.Gray)
                        )
                    }
                }
                granted -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        items(songs) { song -> SongItem(song) }
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(modifier = Modifier.height(280.dp))
                        BasicText(
                            text = "파일을 보려면 권한을 허용해야 합니다.",
                            style = TextStyle(fontSize = 16.sp, color = Color.Gray)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        // 두 번째까지는 다시 요청하고, 세 번 이상 거부하면
                        // 설정 화면으로 이동하는 버튼을 보여준다.
                        // (최신 Android에서는 두 번 거부하면 다이얼로그가 더
                        //  뜨지 않고 바로 거부로 처리되어 설정 버튼으로 넘어간다.)
                        BasicText(
                            text = if (denialCount >= 3) "설정으로 이동"
                                   else "권한 다시 요청하기",
                            style = TextStyle(
                                color = Color(0xFF6200EE),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier
                                .clickable {
                                    if (denialCount >= 3) {
                                        val intent = Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                                        ).apply {
                                            data = Uri.fromParts(
                                                "package", context.packageName, null
                                            )
                                        }
                                        context.startActivity(intent)
                                    } else {
                                        launcher.launch(audioPermission)
                                    }
                                }
                                .padding(horizontal = 24.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun SongItem(song: Song) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                BasicText(
                    text = song.title,
                    style = TextStyle(fontSize = 16.sp),
                    maxLines = 1
                )
                BasicText(
                    text = song.artist,
                    style = TextStyle(fontSize = 14.sp, color = Color.Gray),
                    maxLines = 1
                )
            }
            BasicText(
                text = formatDuration(song.durationMs),
                style = TextStyle(fontSize = 14.sp, color = Color.Gray),
                modifier = Modifier.padding(start = 12.dp)
            )
        }
    }

    private fun loadSongs(): List<Song> {
        val result = mutableListOf<Song>()
        val projection = arrayOf(
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION
        )
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        // IS_MUSIC 조건을 걸면 Download 폴더에 넣은 파일이 빠질 수 있어
        // 오디오 파일 전체를 조회한다.
        contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            sortOrder
        )?.use { cursor ->
            val titleIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val durationIndex = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

            while (cursor.moveToNext()) {
                result.add(
                    Song(
                        title = cursor.getString(titleIndex) ?: "제목 없음",
                        artist = cursor.getString(artistIndex)
                            ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                            ?: "알 수 없는 가수",
                        durationMs = cursor.getLong(durationIndex)
                    )
                )
            }
        }
        return result
    }

    private fun formatDuration(durationMs: Long): String {
        val totalSeconds = durationMs / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "%d:%02d".format(minutes, seconds)
    }
}
