package com.example.data.backup

import com.example.model.DateFilterOption
import com.example.model.SmartFilterConfig
import com.example.model.StatusFilterOption
import com.example.model.TaskPriority
import com.example.model.TaskSortOrder
import org.json.JSONArray
import org.json.JSONObject

object SmartFilterSerializer {
  fun toJson(config: SmartFilterConfig): String {
    return JSONObject().apply {
      put("query", config.query)
      put("dateFilter", config.dateFilter.name)
      put("statusFilter", config.statusFilter.name)
      put("priorities", JSONArray(config.priorities.map { it.name }))
      put("listIds", JSONArray(config.listIds.toList()))
      put("projectIds", JSONArray(config.projectIds.toList()))
      put("tagIds", JSONArray(config.tagIds.toList()))
      put("onlyFavorites", config.onlyFavorites)
      put("onlyWithReminders", config.onlyWithReminders)
      put("sortOrder", config.sortOrder.name)
    }.toString()
  }

  fun fromJson(json: String): SmartFilterConfig {
    return try {
      val obj = JSONObject(json)
      val prioritiesArr = obj.optJSONArray("priorities") ?: JSONArray()
      val priorities =
        (0 until prioritiesArr.length())
          .mapNotNull { i ->
            val name = prioritiesArr.optString(i)
            TaskPriority.entries.firstOrNull { it.name == name }
          }
          .toSet()

      val listIds = readLongSet(obj.optJSONArray("listIds"))
      val projectIds = readLongSet(obj.optJSONArray("projectIds"))
      val tagIds = readLongSet(obj.optJSONArray("tagIds"))

      SmartFilterConfig(
        query = obj.optString("query", ""),
        dateFilter =
          DateFilterOption.entries.firstOrNull { it.name == obj.optString("dateFilter") }
            ?: DateFilterOption.ALL,
        statusFilter =
          StatusFilterOption.entries.firstOrNull { it.name == obj.optString("statusFilter") }
            ?: StatusFilterOption.ACTIVE,
        priorities = priorities,
        listIds = listIds,
        projectIds = projectIds,
        tagIds = tagIds,
        onlyFavorites = obj.optBoolean("onlyFavorites", false),
        onlyWithReminders = obj.optBoolean("onlyWithReminders", false),
        sortOrder =
          TaskSortOrder.entries.firstOrNull { it.name == obj.optString("sortOrder") }
            ?: TaskSortOrder.DUE_DATE,
      )
    } catch (_: Exception) {
      SmartFilterConfig()
    }
  }

  private fun readLongSet(arr: JSONArray?): Set<Long> {
    if (arr == null) return emptySet()
    val out = mutableSetOf<Long>()
    for (i in 0 until arr.length()) {
      out.add(arr.optLong(i))
    }
    return out
  }
}
