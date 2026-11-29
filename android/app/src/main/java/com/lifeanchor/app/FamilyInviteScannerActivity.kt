package com.lifeanchor.app

import android.Manifest
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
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
    private lateinit var preview: FrameLayout
    private lateinit var guide: InvitationCameraGuide
    private lateinit var feedback: TextView
    private var cameraRequested = false
    private var previewStarted = false
    private var returningInvite = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cameraRequested = savedInstanceState?.getBoolean("cameraRequested") ?: false
        val paper = PaperTexture(this)
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.isNavigationBarContrastEnforced = false
            @Suppress("DEPRECATION")
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
        }
        val page = ScrollView(this).apply {
            background = paper
            if (Build.VERSION.SDK_INT >= 30) {
                setOnApplyWindowInsetsListener { view, insets ->
                    val safe = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
                    val navigation = insets.getInsets(WindowInsets.Type.navigationBars())
                    paper.setNavigationEdges(navigation.left, navigation.right, navigation.bottom)
                    insets
                }
            }
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(18))
            eyebrow("Life Anchor")
            heading("Scan a family invitation")
            copy("Line up the QR code from the other phone inside the frame.")
            scanner = BarcodeView(context).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE))
            }
            guide = InvitationCameraGuide(context) { scanner.framingRect }
            preview = FrameLayout(context).apply {
                val rim = surface(Palette.ink)
                val inset = dp(3)
                background = rim
                clipToOutline = true
                setPadding(inset, inset, inset, inset)
                addView(FrameLayout(context).apply {
                    outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: Outline) {
                            outline.setRoundRect(0, 0, view.width, view.height, rim.cornerRadius - inset)
                        }
                    }
                    clipToOutline = true
                    addView(scanner, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
                    addView(guide, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
                }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
                visibility = View.GONE
            }
            val frameHeight = (resources.configuration.screenHeightDp * .42f).toInt().coerceIn(120, 280)
            addView(preview, LinearLayout.LayoutParams(MATCH_PARENT, dp(frameHeight)).apply { topMargin = dp(12) })
            gap(8)
            feedback = status()
            action("Enter a code instead") {
                setResult(RESULT_OK, Intent().putExtra(ENTER_CODE, true))
                finish()
            }
            action("Cancel", Tone.TEXT) { finish() }
        }
        page.addView(contentColumn(content), FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        setContentView(page)
        page.requestApplyInsets()
        if (Build.VERSION.SDK_INT >= 30) {
            val status = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            window.insetsController?.setSystemBarsAppearance(status, status or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
        }
        scanner.addStateListener(object : CameraPreview.StateListener {
            override fun previewSized() { guide.invalidate() }
            override fun previewStarted() {
                guide.invalidate()
                if (ValueAnimator.areAnimatorsEnabled()) {
                    guide.alpha = .7f
                    guide.animate().alpha(1f).setDuration(150)
                        .setInterpolator(PathInterpolator(.2f, 0f, 0f, 1f)).start()
                }
            }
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
                feedback.text = "Allow camera access to scan the invitation."
                requestPermissions(arrayOf(Manifest.permission.CAMERA), CAMERA_PERMISSION)
            }
            else -> showCameraIssue("Camera access is unavailable. You can enter the invitation code instead.")
        }
    }

    override fun onPause() {
        guide.animate().cancel()
        guide.alpha = 1f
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
        preview.visibility = View.VISIBLE
        scanner.resume()
    }

    private fun showCameraIssue(message: String) {
        preview.visibility = View.GONE
        feedback.text = message
    }

    companion object {
        const val REQUEST = 4301
        const val INVITE_CODE = "familyInviteCode"
        const val ENTER_CODE = "enterFamilyInviteCode"
        private const val CAMERA_PERMISSION = 4302
    }
}

private class InvitationCameraGuide(context: Context, private val framingRect: () -> Rect?) : View(context) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shade = Path()
    private val corners = Path()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        val frame = framingRect() ?: return
        val left = frame.left.toFloat()
        val top = frame.top.toFloat()
        val right = frame.right.toFloat()
        val bottom = frame.bottom.toFloat()
        val corner = minOf(context.dp(22).toFloat(), frame.width() / 4f, frame.height() / 4f)

        shade.reset()
        shade.fillType = Path.FillType.EVEN_ODD
        shade.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        shade.addRect(left, top, right, bottom, Path.Direction.CW)
        ink.style = Paint.Style.FILL
        ink.color = 0x7820271F
        canvas.drawPath(shade, ink)

        corners.reset()
        corners.moveTo(left, top + corner)
        corners.lineTo(left, top)
        corners.lineTo(left + corner, top)
        corners.moveTo(right - corner, top)
        corners.lineTo(right, top)
        corners.lineTo(right, top + corner)
        corners.moveTo(right, bottom - corner)
        corners.lineTo(right, bottom)
        corners.lineTo(right - corner, bottom)
        corners.moveTo(left + corner, bottom)
        corners.lineTo(left, bottom)
        corners.lineTo(left, bottom - corner)
        ink.style = Paint.Style.STROKE
        ink.strokeJoin = Paint.Join.ROUND
        ink.strokeCap = Paint.Cap.ROUND
        ink.strokeWidth = context.dp(7).toFloat()
        ink.color = Palette.ink
        canvas.drawPath(corners, ink)
        ink.strokeWidth = context.dp(3).toFloat()
        ink.color = Palette.mint
        canvas.drawPath(corners, ink)
    }
}
