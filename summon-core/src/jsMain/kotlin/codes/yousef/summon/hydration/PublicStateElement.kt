package codes.yousef.summon.hydration

import kotlinx.browser.document

internal actual fun readPublicStateElement(id: String): String? =
    runCatching { document.getElementById(id)?.textContent }.getOrNull()
