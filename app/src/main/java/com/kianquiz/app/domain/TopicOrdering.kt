package com.kianquiz.app.domain

/** A topic as shown in filter menus: how many questions it has and when it first entered the bank. */
data class TopicInfo(
    val name: String,
    val count: Int,
    val firstAddedAt: Long
)

/** Auto order follows the time a topic first appeared in the bank; manual order is user-defined. */
enum class TopicSortMode { AUTO, MANUAL }

/**
 * Pure ordering rules for the topic filter list. Manual order is a preference, not data:
 * unknown topics are appended (newest first) and vanished topics are dropped on resolve.
 */
object TopicOrdering {

    fun autoOrder(topics: List<TopicInfo>): List<TopicInfo> =
        topics.sortedWith(compareBy<TopicInfo>({ it.firstAddedAt }, { it.name }))

    fun resolve(topics: List<TopicInfo>, mode: TopicSortMode, manualOrder: List<String>): List<TopicInfo> {
        val auto = autoOrder(topics)
        if (mode == TopicSortMode.AUTO) return auto
        val byName = topics.associateBy { it.name }
        val seen = LinkedHashMap<String, TopicInfo>()
        manualOrder.forEach { name -> byName[name]?.let { seen[name] = it } }
        auto.forEach { topic -> if (topic.name !in seen) seen[topic.name] = topic }
        return seen.values.toList()
    }

    /** Moves [topic] by [delta] positions, clamped to the edges; returns the same list when nothing changes. */
    fun move(order: List<String>, topic: String, delta: Int): List<String> {
        val index = order.indexOf(topic)
        if (index < 0 || delta == 0) return order
        val target = (index + delta).coerceIn(0, order.lastIndex)
        if (target == index) return order
        val mutable = order.toMutableList()
        mutable.removeAt(index)
        mutable.add(target, topic)
        return mutable
    }

    /** Keeps saved names that still exist, drops duplicates, and appends missing topics in auto order. */
    fun merge(saved: List<String>, topics: List<TopicInfo>): List<String> {
        val available = topics.map { it.name }.toSet()
        val result = LinkedHashMap<String, Unit>()
        saved.forEach { name -> if (name in available) result[name] = Unit }
        autoOrder(topics).forEach { topic -> result[topic.name] = Unit }
        return result.keys.toList()
    }
}
