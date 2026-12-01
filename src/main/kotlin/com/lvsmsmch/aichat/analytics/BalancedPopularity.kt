package com.lvsmsmch.aichat.analytics

/** A person's entire activity has a budget of one vote, regardless of repetitions or catalogue size. */
object BalancedPopularity {
    data class Signal(val user: String, val entity: String, val weight: Double = 1.0)
    fun prior(key: String): Double {
        val bytes = java.security.MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        return (java.nio.ByteBuffer.wrap(bytes).long ushr 1).toDouble() / Long.MAX_VALUE
    }
    const val MIN_AUDIENCE = 20
    const val MIN_ENTITY_AUDIENCE = 5
    fun scores(signals: List<Signal>): Map<String, Double> {
        val users = signals.groupBy { it.user }
        if (users.size < MIN_AUDIENCE) return emptyMap()
        val votes = HashMap<String, Double>()
        val audiences = HashMap<String, Int>()
        for (items in users.values) {
            val unique = items.groupBy { it.entity }.mapValues { (_, rows) -> rows.maxOf { it.weight.coerceIn(0.0, 3.0) } }
            val total = unique.values.sum()
            if (total <= 0) continue
            for ((entity, weight) in unique) {
                votes.merge(entity, weight / total, Double::plus)
                audiences.merge(entity, 1, Int::plus)
            }
        }
        return votes.filterKeys { audiences.getValue(it) >= MIN_ENTITY_AUDIENCE }
            .mapValues { (_, votes) -> (votes / users.size).coerceIn(0.0, 1.0) }
    }
}
