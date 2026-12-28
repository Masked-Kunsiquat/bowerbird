package com.lattice.features.settings

import com.lattice.core.ui.testing.english

/** A Data screen result's English text (#171: the message carries its card and kind too). */
fun DataMessage?.english(): String? = this?.text.english()
