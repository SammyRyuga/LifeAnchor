package com.lifeanchor.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.zxing.BarcodeFormat
import com.google.zxing.ResultPoint
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.BarcodeResult
import com.journeyapps.barcodescanner.BarcodeView
import com.journeyapps.barcodescanner.CameraPreview
import com.journeyapps.barcodescanner.DefaultDecoderFactory

class FamilyInviteScannerActivity : Activity() {
    private lateinit var scanner: BarcodeView
    private lateinit var feedback: TextView
    private var cameraRequested = false
    private var previewStarted = false
    private var returningInvite = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cameraRequested = savedInstanceState?.getBoolean("cameraRequested") ?: false
        val page = ScrollView(this).apply {
            background = PaperTexture(this@FamilyInviteScannerActivity)
            if (Build.VERSION.SDK_INT >= 30) {
                setOnApplyWindowInsetsListener { view, insets ->
                    val safe = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
                    insets
                }
            }
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(18))
            eyebrow("Life Anchor")
            heading("Scan a family invitation")
            copy("Point your camera at the QR code shown in Life Anchor on the other phone.")
            feedback = status()
            scanner = BarcodeView(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE))
                visibility = View.GONE
            }
            addView(scanner, LinearLayout.LayoutParams(MATCH_PARENT, dp(280)).apply { topMargin = dp(12) })
            action("Enter a code instead") {
                setResult(RESULT_OK, Intent().putExtra(ENTER_CODE, true))
                finish()
            }
            action("Cancel", Tone.TEXT) { finish() }
        }
        page.addView(content)
        setContentView(page)
        scanner.addStateListener(object : CameraPreview.StateListener {
            override fun previewSized() = Unit
            override fun previewStarted() = Unit
            override fun previewStopped() = Unit
            override fun cameraClosed() = Unit
            override fun cameraError(error: Exception) {
                showCameraIssue("Couldn’t open the camera. You can enter the invitation code instead.")
            }
        })
        scanner.decodeContinuous(object : BarcodeCallback {
            override fun possibleResultPoints(resultPoints: List<ResultPoint>) = Unit

            override fun barcodeResult(result: BarcodeResult) {
                if (returningInvite || isFinishing) return
                val code = FamilyInvitation.fromQr(result.text)
                if (code == null) {
                    val message = "That QR code isn’t a Life Anchor invitation. Try the code shown in the app."
                    if (feedback.text != message) feedback.text = message
                    return
                }
                returningInvite = true
                setResult(RESULT_OK, Intent().putExtra(INVITE_CODE, code))
                finish()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        when {
            !packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) ->
                showCameraIssue("There’s no camera available. You can enter the invitation code instead.")
            checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED -> startPreview()
            !cameraRequested -> {
                cameraRequested = true
                requestPermissions(arrayOf(Manifest.permission.CAMERA), CAMERA_PERMISSION)
            }
            else -> showCameraIssue("Camera access is unavailable. You can enter the invitation code instead.")
        }
    }

    override fun onPause() {
        scanner.pause()
        previewStarted = false
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("cameraRequested", cameraRequested)
        super.onSaveInstanceState(outState)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode != CAMERA_PERMISSION) return
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) startPreview()
        else showCameraIssue("Camera access was declined. You can enter the invitation code instead.")
    }

    private fun startPreview() {
        if (previewStarted || isFinishing) return
        previewStarted = true
        feedback.text = "Looking for an invitation…"
        scanner.visibility = View.VISIBLE
        scanner.resume()
    }

    private fun showCameraIssue(message: String) {
        scanner.visibility = View.GONE
        feedback.text = message
    }

    companion object {
        const val REQUEST = 4301
        const val INVITE_CODE = "familyInviteCode"
        const val ENTER_CODE = "enterFamilyInviteCode"
        private const val CAMERA_PERMISSION = 4302
    }
}
