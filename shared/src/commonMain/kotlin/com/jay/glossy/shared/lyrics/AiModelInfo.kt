package com.jay.glossy.shared.lyrics

data class AiModelInfo(
    val id: String,
    val name: String = id,
    val inputUsdPerMTok: Double? = null,
    val outputUsdPerMTok: Double? = null,
    val contextLength: Int? = null,
    val tokensPerSecond: Double? = null,
    val isFree: Boolean? = null,
) {
    val free: Boolean get() = (isFree != false) && inputUsdPerMTok == 0.0 && outputUsdPerMTok == 0.0
}
