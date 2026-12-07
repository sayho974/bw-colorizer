package com.sayho.bwcolor

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.exifinterface.media.ExifInterface
import java.util.concurrent.Executors
import kotlin.math.max

class MainActivity : AppCompatActivity() {
    private val ui = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val renderer = Executors.newSingleThreadExecutor()
    private lateinit var colorizer: Colorizer

    private lateinit var compare: CompareView
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var strip: LinearLayout
    private lateinit var colorBar: SeekBar
    private lateinit var filterBar: SeekBar
    private lateinit var saveBtn: Button
    private lateinit var shareBtn: Button
    private var settingsRefresh: (() -> Unit)? = null

    private var lab: LabImage? = null
    private var previewLab: LabImage? = null
    private var selected = 0
    private var generation = 0
    private val thumbViews = ArrayList<ImageView>()
    private val labels = ArrayList<TextView>()

    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) load(uri)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        colorizer = try {
            Colorizer(this)
        } catch (t: Throwable) {
            CrashReporter.record(this, "STARTUP ERROR", "Colorizer init", t)
            throw t
        }
        buildUi()
        // Photo sent to the app from the gallery's Share menu.
        if (intent?.action == Intent.ACTION_SEND) {
            @Suppress("DEPRECATION")
            val u = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            if (u != null) load(u)
        }
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#101014"))
            setPadding(0, dp(24), 0, 0)
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(4))
        }
        val title = TextView(this).apply {
            text = "B&W Colorizer"; setTextColor(Color.WHITE); textSize = 20f; typeface = Typeface.DEFAULT_BOLD
        }
        top.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val open = smallButton("Open") { picker.launch("image/*") }
        saveBtn = smallButton("Save") { save(false) }
        shareBtn = smallButton("Share") { save(true) }
        saveBtn.isEnabled = false; shareBtn.isEnabled = false
        val gear = smallButton("\u2699") { showSettings() }
        gear.contentDescription = "Settings"
        top.addView(gear)
        root.addView(top)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(12), dp(2))
        }
        actions.addView(open); actions.addView(saveBtn); actions.addView(shareBtn)
        root.addView(actions)

        val stage = FrameLayout(this)
        compare = CompareView(this)
        stage.addView(compare, FrameLayout.LayoutParams(-1, -1))
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        progress = ProgressBar(this).apply { visibility = View.GONE }
        status = TextView(this).apply {
            text = "Tap Open and pick a black and white photo.\nEverything runs on your phone, no internet."
            setTextColor(Color.parseColor("#B8B8C4")); textSize = 15f; gravity = Gravity.CENTER
            setPadding(dp(24), dp(8), dp(24), dp(8))
        }
        box.addView(progress); box.addView(status)
        stage.addView(box, FrameLayout.LayoutParams(-1, -1))
        root.addView(stage, LinearLayout.LayoutParams(-1, 0, 1f))

        colorBar = seek("Color", 100, 200, root) { schedule() }
        filterBar = seek("Filter", 100, 100, root) { schedule() }

        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(8), dp(6), dp(8), dp(10)) }
        scroll.addView(strip)
        root.addView(scroll, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        buildStrip()
        setContentView(root)
    }

    private fun smallButton(t: String, click: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; setTextColor(Color.WHITE); textSize = 14f
        background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(Color.parseColor("#2A2A36")) }
        minWidth = 0; minimumWidth = 0
        setPadding(dp(14), 0, dp(14), 0)
        layoutParams = LinearLayout.LayoutParams(-2, dp(38)).apply { leftMargin = dp(6) }
        setOnClickListener { click() }
    }

    private fun seek(name: String, start: Int, max: Int, parent: LinearLayout, onChange: () -> Unit): SeekBar {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
        }
        row.addView(TextView(this).apply { text = name; setTextColor(Color.parseColor("#B8B8C4")); textSize = 13f }, LinearLayout.LayoutParams(dp(56), -2))
        val sb = SeekBar(this).apply {
            this.max = max; progress = start
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) onChange() }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        row.addView(sb, LinearLayout.LayoutParams(0, dp(40), 1f))
        parent.addView(row)
        return sb
    }

    private fun buildStrip() {
        strip.removeAllViews(); thumbViews.clear(); labels.clear()
        Filters.all.forEachIndexed { i, f ->
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(4), 0, dp(4), 0)
                setOnClickListener { selectFilter(i) }
            }
            val iv = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(Color.parseColor("#2A2A36"))
            }
            val tv = TextView(this).apply {
                text = f.name; textSize = 11f; setTextColor(Color.parseColor("#B8B8C4")); gravity = Gravity.CENTER
                maxLines = 1
            }
            cell.addView(iv, LinearLayout.LayoutParams(dp(68), dp(68)))
            cell.addView(tv, LinearLayout.LayoutParams(dp(68), -2))
            strip.addView(cell)
            thumbViews.add(iv); labels.add(tv)
        }
        highlight()
    }

    private fun highlight() {
        labels.forEachIndexed { i, tv ->
            tv.setTextColor(if (i == selected) Color.WHITE else Color.parseColor("#8C8C98"))
            tv.typeface = if (i == selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            thumbViews[i].alpha = if (i == selected) 1f else 0.78f
        }
    }

    private fun selectFilter(i: Int) {
        selected = i; highlight(); schedule()
    }

    // ---------- loading and colorizing ----------

    private fun decode(uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > Colorizer.MAX_SIDE * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        var bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val long = max(bmp.width, bmp.height)
        if (long > Colorizer.MAX_SIDE) {
            val s = Colorizer.MAX_SIDE.toFloat() / long
            bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt().coerceAtLeast(1), (bmp.height * s).toInt().coerceAtLeast(1), true)
        }
        val rot = try {
            contentResolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } ?: 1
        } catch (e: Exception) { 1 }
        val m = Matrix()
        when (rot) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            else -> return bmp
        }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    private fun busy(msg: String?) {
        progress.visibility = if (msg != null) View.VISIBLE else View.GONE
        status.visibility = if (msg != null) View.VISIBLE else View.GONE
        if (msg != null) status.text = msg
    }

    private fun load(uri: Uri) {
        busy("Colorizing on your phone...\nThis can take 5 to 20 seconds.")
        saveBtn.isEnabled = false; shareBtn.isEnabled = false
        compare.after = null
        worker.execute {
            try {
                val bmp = decode(uri)
                if (bmp == null) { ui.post { busy("Could not open that image."); } ; return@execute }
                ui.post { compare.before = bmp }
                val result = colorizer.colorize(bmp)
                val pv = result.scaled(1280)
                val th = result.scaled(110)
                lab = result; previewLab = pv
                ui.post {
                    renderThumbs(th)
                    busy(null)
                    saveBtn.isEnabled = true; shareBtn.isEnabled = true
                    schedule()
                }
            } catch (t: Throwable) {
                CrashReporter.record(this, "ERROR", "Colorize photo", t)
                ui.post { busy("Colorizing failed: ${t.javaClass.simpleName} ${t.message ?: ""}") }
            }
        }
    }

    private fun renderThumbs(th: LabImage) {
        renderer.execute {
            val c = colorBar.progress / 100f
            Filters.all.forEachIndexed { i, f ->
                val px = Filters.render(th, f, c, 1f)
                val bm = Bitmap.createBitmap(px, th.w, th.h, Bitmap.Config.ARGB_8888)
                ui.post { thumbViews[i].setImageBitmap(bm) }
            }
        }
    }

    /** Re-render the big preview for the current filter and sliders. */
    private fun schedule() {
        val pv = previewLab ?: return
        val g = ++generation
        val f = Filters.all[selected]
        val color = colorBar.progress / 100f
        val amount = filterBar.progress / 100f
        renderer.execute {
            if (g != generation) return@execute
            val px = Filters.render(pv, f, color, amount)
            val bm = Bitmap.createBitmap(px, pv.w, pv.h, Bitmap.Config.ARGB_8888)
            ui.post { if (g == generation) compare.after = bm }
        }
    }

    // ---------- saving ----------

    private fun save(share: Boolean) {
        val full = lab ?: return
        val f = Filters.all[selected]
        val color = colorBar.progress / 100f
        val amount = filterBar.progress / 100f
        Toast.makeText(this, "Saving...", Toast.LENGTH_SHORT).show()
        renderer.execute {
            try {
                val px = Filters.render(full, f, color, amount)
                val bm = Bitmap.createBitmap(px, full.w, full.h, Bitmap.Config.ARGB_8888)
                val name = "colorized_${System.currentTimeMillis()}.jpg"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    if (Build.VERSION.SDK_INT >= 29) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/BWColorizer")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("cannot create file")
                contentResolver.openOutputStream(uri)?.use { bm.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                if (Build.VERSION.SDK_INT >= 29) {
                    val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                    contentResolver.update(uri, done, null, null)
                }
                ui.post {
                    if (share) {
                        val i = Intent(Intent.ACTION_SEND).apply {
                            type = "image/jpeg"; putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(i, "Share"))
                    } else {
                        Toast.makeText(this, "Saved to Pictures/BWColorizer", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (t: Throwable) {
                CrashReporter.record(this, "ERROR", if (share) "Share photo" else "Save photo", t)
                ui.post { Toast.makeText(this, "Save failed: ${t.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    // ---------- settings ----------

    private fun showSettings() {
        val overlay = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#101014")) }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(28), dp(16), dp(16))
        }
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(TextView(this).apply {
            text = "Settings"; setTextColor(Color.WHITE); textSize = 20f; typeface = Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(smallButton("Close") { (overlay.parent as? ViewGroup)?.removeView(overlay) })
        col.addView(head)

        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(box, LinearLayout.LayoutParams(-1, 0, 1f))
        settingsRefresh = {
            box.removeAllViews()
            fillCrashSection(box)
        }
        settingsRefresh?.invoke()

        col.addView(TextView(this).apply {
            text = "Crash reports stay on this phone. Nothing is uploaded.\nVersion " + versionText()
            setTextColor(Color.parseColor("#8C8C98")); textSize = 12f
            setPadding(0, dp(16), 0, 0)
        })

        overlay.addView(col, FrameLayout.LayoutParams(-1, -1))
        (window.decorView as ViewGroup).addView(overlay, ViewGroup.LayoutParams(-1, -1))
    }

    private fun versionText(): String = try {
        val pi = packageManager.getPackageInfo(packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()
        "${pi.versionName} ($code)"
    } catch (t: Throwable) {
        "?"
    }

    private fun fillCrashSection(parent: LinearLayout) {
        val report = CrashReporter.pending(this)
        parent.addView(TextView(this).apply {
            text = "Crash report"; setTextColor(Color.WHITE); textSize = 16f; typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(22), 0, 0)
        })
        parent.addView(TextView(this).apply {
            text = if (report != null) "A crash report from the last crash is saved on this phone."
            else "No crash report saved."
            setTextColor(Color.parseColor("#B8B8C4")); textSize = 13f
            setPadding(0, dp(6), 0, dp(10))
        })
        if (report == null) return
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#17171E")) }
        scroll.addView(TextView(this).apply {
            text = report; setTextColor(Color.parseColor("#B8B8C4")); textSize = 11f
            typeface = Typeface.MONOSPACE; setPadding(dp(10), dp(10), dp(10), dp(10))
        })
        parent.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, 0)
        }
        row.addView(smallButton("Share report") {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "B&W Colorizer crash report")
                putExtra(Intent.EXTRA_TEXT, report)
            }
            runCatching { startActivity(Intent.createChooser(send, "Send report")) }
        })
        row.addView(smallButton("Delete report") {
            CrashReporter.clear(this)
            Toast.makeText(this, "Crash report deleted", Toast.LENGTH_SHORT).show()
            settingsRefresh?.invoke()
        })
        parent.addView(row)
    }

    override fun onDestroy() {
        super.onDestroy()
        colorizer.close()
    }
}
