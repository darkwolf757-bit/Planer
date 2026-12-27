package com.example.shift

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class DayType(val id: Int, val name: String, val color: Long, val pay: Long)
data class Cycle(val name: String, val ids: List<Int>)
data class Op(val id: Long, val date: String, val title: String, val amount: Long)
data class AppData(
    val types: List<DayType> = listOf(
        DayType(1, "Рабочий", 0xFF3B82F6, 3000),
        DayType(2, "Выходной", 0xFF22C55E, 0),
        DayType(3, "Ночная", 0xFF8B5CF6, 4000)
    ),
    val cycles: List<Cycle> = listOf(
        Cycle("2/2", listOf(1, 1, 2, 2)),
        Cycle("5/2 (с пн)", listOf(1, 1, 1, 1, 1, 2, 2))
    ),
    val days: Map<String, Int> = emptyMap(),
    val ops: List<Op> = emptyList()
)

private fun <T> JSONArray.list(f: (JSONObject) -> T) = List(length()) { f(getJSONObject(it)) }

fun load(c: Context): AppData {
    val s = c.getSharedPreferences("data", 0).getString("json", null) ?: return AppData()
    val o = JSONObject(s)
    val d = o.getJSONObject("days")
    return AppData(
        o.getJSONArray("types").list { DayType(it.getInt("id"), it.getString("n"), it.getLong("c"), it.getLong("p")) },
        o.getJSONArray("cycles").list { x ->
            val a = x.getJSONArray("ids")
            Cycle(x.getString("n"), List(a.length()) { a.getInt(it) })
        },
        d.keys().asSequence().associateWith { d.getInt(it) },
        o.getJSONArray("ops").list { Op(it.getLong("id"), it.getString("d"), it.getString("t"), it.getLong("a")) }
    )
}

fun save(c: Context, a: AppData) {
    val o = JSONObject()
        .put("types", JSONArray(a.types.map { JSONObject().put("id", it.id).put("n", it.name).put("c", it.color).put("p", it.pay) }))
        .put("cycles", JSONArray(a.cycles.map { JSONObject().put("n", it.name).put("ids", JSONArray(it.ids)) }))
        .put("days", JSONObject(a.days))
        .put("ops", JSONArray(a.ops.map { JSONObject().put("id", it.id).put("d", it.date).put("t", it.title).put("a", it.amount) }))
    c.getSharedPreferences("data", 0).edit().putString("json", o.toString()).apply()
}
