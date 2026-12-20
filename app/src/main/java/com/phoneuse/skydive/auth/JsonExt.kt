// Ported from freefall (https://github.com/colonelpanic8/freefall, 96edb63), MIT, Copyright (c) 2026 Ivan Malison.
// See app/src/main/java/com/phoneuse/skydive/LICENSE-freefall.
package com.phoneuse.skydive.auth

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
