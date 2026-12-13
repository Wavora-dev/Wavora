package com.wavora.app.report

import android.os.Build

actual fun platformEnvironmentInfo(): String =
    "- Platform: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
        "- Device: ${Build.MANUFACTURER} ${Build.MODEL}"
