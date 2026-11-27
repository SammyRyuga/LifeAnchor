package com.lifeanchor.app

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FamilyInvitationTest {
    private val code = "0123456789abcdef0123456789abcdef"

    @Test fun `generated QR can be read as a family invitation`() {
        val qr = FamilyInvitation.qr(code, 246)
        val pixels = IntArray(qr.width * qr.height) { index ->
            if (qr[index % qr.width, index / qr.width]) 0xff000000.toInt() else 0xffffffff.toInt()
        }
        val photo = RGBLuminanceSource(qr.width, qr.height, pixels)
        val decoded = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(photo)))
        assertEquals(code, FamilyInvitation.fromQr(decoded.text))
    }

    @Test fun `scanner accepts only Life Anchor family invitations`() {
        assertNull(FamilyInvitation.fromQr("https://example.com/$code"))
        assertNull(FamilyInvitation.fromQr(code))
        assertNull(FamilyInvitation.fromQr("lifeanchor:family:v2:$code"))
        assertNull(FamilyInvitation.fromQr("lifeanchor:family:v1:${code}0"))
        assertNull(FamilyInvitation.fromQr("lifeanchor:family:v1:${"z".repeat(32)}"))
    }

    @Test fun `manual entry accepts a pasted code regardless of case`() {
        assertEquals(code, FamilyInvitation.parseCode("  ${code.uppercase()}\n"))
        assertNull(FamilyInvitation.parseCode("01234"))
    }
}
