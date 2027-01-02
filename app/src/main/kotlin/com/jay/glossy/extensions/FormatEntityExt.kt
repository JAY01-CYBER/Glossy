/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.extensions

import com.jay.glossy.db.entities.FormatEntity

fun FormatEntity.isLosslessMaster(): Boolean = isLosslessMasterFormat(mimeType, codecs)
