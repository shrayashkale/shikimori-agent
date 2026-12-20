package com.phoneuse.risk

/** What a step can do that may need the user's OK, the most serious first. [CHANGE]: a setting or saved state. */
enum class RiskCategory { MONEY, SECURITY, DELETE, SEND, CHANGE }

/** The more serious of two; null is none. */
fun severer(a: RiskCategory?, b: RiskCategory?): RiskCategory? = listOfNotNull(a, b).minOrNull()
