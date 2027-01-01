package com.example.navreader

/** Built from real Maps notifications (title, shortCriticalText, subText, progress). */
data class Nav(val maneuver: String, val distance: String, val road: String,
               val eta: String, val remaining: String, val exit: String = "") {
    fun arrow() = when (maneuver) {
        "turn_left", "sharp_left" -> "⬅"
        "turn_right", "sharp_right" -> "➡"
        "slight_left" -> "↖"
        "slight_right" -> "↗"
        "u_turn" -> "⬇"
        "rerouting" -> "…"
        else -> "⬆"
    }
}

object MapsParser {
    private val distance = Regex(
        """^\s*[\d০-৯]+(?:[.,][\d০-৯]+)?\s*(km|mi|ft|m|কিলোমিটার|কিমি|কি\.মি\.|মিটার|মি)\s*$"""
    )

    // Order matters: specific phrases come before general ones.
    private val maneuvers = listOf(
        "rerouting" to listOf("rerouting"),
        "u_turn" to listOf("u-turn", "u turn", "ইউ-টার্ন", "ইউ টার্ন"),
        "roundabout" to listOf("roundabout", "গোলচত্বর"),
        "slight_left" to listOf("slight left", "keep left"),
        "slight_right" to listOf("slight right", "keep right"),
        "sharp_left" to listOf("sharp left"),
        "sharp_right" to listOf("sharp right"),
        "exit" to listOf("take exit", "take the exit"),
        "turn_left" to listOf("turn left", "বাঁ দিকে", "বাম দিকে"),
        "turn_right" to listOf("turn right", "ডান দিকে"),
        "straight" to listOf("continue", "head ", "straight", "সোজা"),
        "arrived" to listOf("arrived", "you have reached", "পৌঁছে গেছেন")
    )

    fun parse(title: String, short: String, sub: String, progress: Int, max: Int): Nav {
        // Title is either "550 m · Turn left onto X" or just "Turn left onto X".
        val head = title.substringBefore(" · ", "")
        val hasDistance = distance.matches(head)
        val instruction = if (hasDistance) title.substringAfter(" · ") else title
        val next = if (hasDistance) head.trim() else short.ifBlank { "not given" }
        val lower = instruction.lowercase()
        val maneuver = maneuvers.firstOrNull { (_, w) -> w.any { it in lower } }?.first ?: "unknown"
        val road = listOf(" onto ", " toward ", " on ")
            .firstOrNull { it in instruction }
            ?.let { instruction.substringAfter(it).substringBefore("/") } ?: "-"
        val remaining = if (maneuver != "rerouting" && max > 0) "${max - progress} m (to verify)" else "-"
        return Nav(maneuver, if (next == "not given") "" else next,
            if (road == "-") instruction else road, sub.removePrefix("Arrive").trim(),
            if (maneuver != "rerouting" && max > 0) "%.1f km".format((max - progress) / 1000.0) else "",
            Regex("""(\d+)(?:st|nd|rd|th) exit""").find(instruction)?.groupValues?.get(1).orEmpty())
    }
}
