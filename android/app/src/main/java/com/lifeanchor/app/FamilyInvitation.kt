package com.lifeanchor.app

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

internal object FamilyInvitation {
    private const val PREFIX = "lifeanchor:family:v1:"
    private val codePattern = Regex("[a-fA-F0-9]{32}")

    fun parseCode(value: String): String? = value.trim().takeIf(codePattern::matches)?.lowercase()

    fun fromQr(value: String): String? =
        value.takeIf { it.length == PREFIX.length + 32 && it.startsWith(PREFIX) }
            ?.removePrefix(PREFIX)?.let(::parseCode)

    fun qr(code: String, size: Int) = QRCodeWriter().encode(
        PREFIX + requireNotNull(parseCode(code)), BarcodeFormat.QR_CODE, size, size,
    )
}
