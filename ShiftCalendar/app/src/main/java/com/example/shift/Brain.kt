package com.example.shift

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.*
import org.json.JSONArray
import java.io.File

object Brain {
    private var llm: LlmInference? = null
    private var history = ""
    private fun prefs(c: Context) = c.getSharedPreferences("brain", 0)
    fun file(c: Context) = File(c.filesDir, "model.task")

    fun memory(c: Context): List<String> {
        val a = JSONArray(prefs(c).getString("facts", "[]"))
        return List(a.length()) { a.getString(it) }
    }
    fun save(c: Context, facts: List<String>) = prefs(c).edit().putString("facts", JSONArray(facts).toString()).apply()

    suspend fun import(c: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        runCatching {
            val name = c.contentResolver.query(uri, null, null, null, null)!!.use {
                it.moveToFirst(); it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
            }
            require(name.endsWith(".task"))
            synchronized(Brain) { llm?.close(); llm = null }
            c.safeCopy(uri, file(c), 50_000_000L, 6_000_000_000L)
            prefs(c).edit().putString("name", name.lowercase()).apply()
            "Модель загружена. Можно разговаривать."
        }.getOrDefault("Не получилось. Нужен файл .task и достаточно свободной памяти.")
    }

    @Synchronized
    fun ask(c: Context, question: String): String {
        if (!file(c).exists()) return "Я выполняю команды: расход, доход, задача, отметь, таймер, будильник, посчитай, найди, что такое, погода."
        return runCatching {
            val model = llm ?: LlmInference.createFromOptions(c, LlmInference.LlmInferenceOptions.builder()
                .setModelPath(file(c).absolutePath).setMaxTokens(1024).build()).also { llm = it }
            val facts = memory(c).takeLast(15).joinToString("\n").takeLast(700)
            val text = "Ты дружелюбный лис-помощник. Отвечай по-русски, коротко и живо.\n" +
                "Что ты знаешь о хозяине:\n$facts\nНедавний разговор:\n$history\nВопрос: ${question.take(400)}"
            val name = prefs(c).getString("name", "") ?: ""
            val prompt = if ("qwen" in name)
                "<|im_start|>user\n$text<|im_end|>\n<|im_start|>assistant\n"
            else "<start_of_turn>user\n$text<end_of_turn>\n<start_of_turn>model\n"
            val reply = model.generateResponse(prompt).substringBefore("<end_of_turn>").substringBefore("<|im_end|>").trim()
            history = "Хозяин: ${question.take(150)}\nЛис: ${reply.take(250)}"
            reply
        }.getOrElse { "Модель не запустилась. Возможно, не хватает памяти или файл не подходит." }
    }
}

@Composable
fun Chat() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var facts by remember { mutableStateOf(Brain.memory(context)) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { busy = true; reply = "Копирую модель…"; reply = Brain.import(context, uri); busy = false }
    }
    Zone {
        Field(question, "Напишите или «запомни …»") { question = it }
        Button({
            scope.launch {
                busy = true; reply = "Думаю…"
                reply = answer(context, question); facts = Brain.memory(context); question = ""; busy = false
            }
        }, enabled = !busy && question.isNotBlank()) { Text("Отправить") }
        if (reply.isNotEmpty()) Text(reply)
        if (Brain.file(context).exists()) TextButton({ Brain.file(context).delete(); reply = "Модель удалена. Команды работают без неё." }) {
            Text("Удалить модель")
        }
        TextButton({ picker.launch(arrayOf("*/*")) }, enabled = !busy) {
            Text(if (Brain.file(context).exists()) "Заменить модель (.task)" else "Загрузить модель (.task)")
        }
    }
    if (facts.isNotEmpty()) Zone {
        Text("Чему вы меня научили")
        facts.forEach { fact ->
            Row {
                Text(fact, Modifier.weight(1f))
                TextButton({ facts = facts - fact; Brain.save(context, facts) }) { Text("✕") }
            }
        }
    }
}
