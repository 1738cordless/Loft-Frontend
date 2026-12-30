package dev.cordless.loft.core.update

import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

enum class ResumeAnswer { Append, StartOver, AskAgain, Refused }

/** What to do with a reply when [have] bytes were already on the device. */
fun resumeAnswer(code: Int, contentRange: String?, have: Long): ResumeAnswer = when {
    code == 206 && contentRange?.startsWith("bytes $have-") == true -> ResumeAnswer.Append
    code == 200 -> ResumeAnswer.StartOver
    // The server could not continue where we stopped: forget the part and ask for the whole file.
    have > 0 && (code == 206 || code == 416) -> ResumeAnswer.AskAgain
    else -> ResumeAnswer.Refused
}

/** Downloads into a part file and continues it when it can. */
class ApkDownloader(private val requests: UpdateRequests) {
    /** Returns true when the file was finished from an earlier part. [onProgress] is called on an io thread. */
    suspend fun download(build: UpdateBuild, part: File, onProgress: (Long) -> Unit): Boolean {
        val have = part.length()
        if (have > build.size) part.delete()
        if (have == build.size) return true
        if (have in 1 until build.size) {
            if (request(build, part, have, onProgress)) return true
            part.delete()
        }
        if (!request(build, part, 0, onProgress)) throw UpdateException(UpdateProblem.ServerTrouble)
        return false
    }

    /** False when the server wants to be asked again without a range. */
    private suspend fun request(build: UpdateBuild, part: File, have: Long, onProgress: (Long) -> Unit): Boolean {
        val request = updateRequest(build.url, "application/octet-stream")
            // Compressed replies have no usable length or ranges, and an APK is compressed already.
            .header("Accept-Encoding", "identity")
            .apply { if (have > 0) header("Range", "bytes=$have-") }
            .build()
        return requests.run(request) { response ->
            when (resumeAnswer(response.code, response.header("Content-Range"), have)) {
                ResumeAnswer.Append -> response.save(part, have, build.size, onProgress)
                ResumeAnswer.StartOver -> response.save(part, 0, build.size, onProgress)
                ResumeAnswer.AskAgain -> return@run false
                ResumeAnswer.Refused -> throw UpdateException(problemFor(response.code))
            }
            true
        }
    }

    private fun problemFor(code: Int) = when (code) {
        403, 429 -> UpdateProblem.Busy
        404, 410 -> UpdateProblem.FileMissing
        else -> UpdateProblem.ServerTrouble
    }

    private fun Response.save(part: File, from: Long, size: Long, onProgress: (Long) -> Unit) {
        val source = body.byteStream()
        val buffer = ByteArray(BUFFER)
        val step = (size / STEPS).coerceAtLeast(1)
        var done = from
        var told = from
        onProgress(done)
        saving { FileOutputStream(part, from > 0) }.use { out ->
            while (true) {
                val count = source.read(buffer)
                if (count < 0) break
                if (done + count > size) throw UpdateException(UpdateProblem.WrongSize)
                saving { out.write(buffer, 0, count) }
                done += count
                if (done - told >= step || done == size) {
                    told = done
                    onProgress(done)
                }
            }
            saving { out.fd.sync() }
        }
        if (done != size) throw UpdateException(UpdateProblem.WrongSize)
    }

    /** Storage trouble is not network trouble, and needs different words. */
    private inline fun <T> saving(write: () -> T): T = try {
        write()
    } catch (_: IOException) {
        throw UpdateException(UpdateProblem.NoSpace)
    }

    private companion object {
        const val BUFFER = 64 * 1024
        const val STEPS = 200
    }
}
