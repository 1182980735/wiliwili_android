package blbl.cat3399.core.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import blbl.cat3399.feature.player.LocalVideoPlayerActivity
import java.io.File

/**
 * 已下载视频的本地播放入口。
 *
 * 从 DownloadsActivity 抽出，供「下载记录」与「我的 - 离线缓存」共用，
 * 避免两处各写一份 FileProvider 转换逻辑。
 */
object DownloadPlayback {
    fun resolveUri(
        context: Context,
        task: DownloadTask,
    ): Uri? {
        task.savedUri?.takeIf { it.isNotBlank() }?.let { return Uri.parse(it) }
        val path = task.savedPath?.takeIf { it.isNotBlank() } ?: return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            // 旧记录只有外部文件路径时，先复制到应用缓存，
            // 避免 Android 10+ 外部存储权限导致 ExoPlayer 无权读取。
            val dir = File(context.cacheDir, "offline_playback").apply { mkdirs() }
            val safeName = file.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val cached = File(dir, safeName)
            if (!cached.exists() || cached.length() != file.length()) {
                file.copyTo(cached, overwrite = true)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cached)
        }.getOrNull()
    }

    /** @return true 表示已成功启动播放；false 表示文件缺失或读取失败。 */
    fun open(
        context: Context,
        task: DownloadTask,
    ): Boolean {
        val uri = resolveUri(context, task) ?: return false
        context.startActivity(
            Intent(context, LocalVideoPlayerActivity::class.java)
                .setData(uri)
                .putExtra(LocalVideoPlayerActivity.EXTRA_URI, uri.toString())
                .putExtra(LocalVideoPlayerActivity.EXTRA_TITLE, task.title),
        )
        return true
    }
}
