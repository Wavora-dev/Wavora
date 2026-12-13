package com.wavora.app.report

actual fun platformEnvironmentInfo(): String =
    "- Platform: ${System.getProperty("os.name")} ${System.getProperty("os.version")} (${System.getProperty("os.arch")})\n" +
        "- Java: ${System.getProperty("java.version")}"
