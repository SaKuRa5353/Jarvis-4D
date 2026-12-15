package com.contest.offlineassistant.stt

import android.content.Context
import org.vosk.Model
import java.io.File
import java.util.zip.ZipInputStream

object VoskModelLoader {
    fun load(context: Context): Model {
        val modelDirectory = File(context.filesDir, MODEL_DIRECTORY)
        val uuidFile = File(modelDirectory, "uuid")
        if (!uuidFile.exists()) {
            modelDirectory.deleteRecursively()
            modelDirectory.mkdirs()
            context.assets.open(MODEL_ASSET).use { inputStream ->
                ZipInputStream(inputStream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val firstSlash = entry.name.indexOf('/')
                        val relativePath = if (firstSlash >= 0) {
                            entry.name.substring(firstSlash + 1)
                        } else {
                            ""
                        }
                        if (relativePath.isNotBlank()) {
                            val target = File(modelDirectory, relativePath)
                            if (entry.isDirectory) {
                                target.mkdirs()
                            } else {
                                target.parentFile?.mkdirs()
                                target.outputStream().use(zip::copyTo)
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }
        }
        return Model(modelDirectory.absolutePath)
    }

    private const val MODEL_ASSET = "model-small.zip"
    private const val MODEL_DIRECTORY = "model"
}
