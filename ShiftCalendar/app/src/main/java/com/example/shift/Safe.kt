package com.example.shift

import android.content.Context
import android.net.Uri
import java.io.File

/** Копирует выбранный файл через временный: лимит размера, запас места, проверка заголовка. */
fun Context.safeCopy(uri: Uri, target: File, min: Long, max: Long, header: String = "") {
    val temp = File(target.parentFile, target.name + ".tmp")
    try {
        var total = 0L
        contentResolver.openInputStream(uri)!!.use { input ->
            temp.outputStream().use { out ->
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    check(total <= max && filesDir.usableSpace > 300_000_000L)
                    out.write(buffer, 0, n)
                }
            }
        }
        check(total >= min)
        if (header.isNotEmpty()) temp.inputStream().use {
            val start = ByteArray(header.length)
            check(it.read(start) == header.length && String(start) == header)
        }
        check(temp.renameTo(target))
    } finally {
        temp.delete()
    }
}
