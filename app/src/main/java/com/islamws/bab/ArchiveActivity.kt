package com.islamws.bab

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.Executors

/**
 * What is inside an archive, in Bab's own window: the list, extract into the
 * folder downloads go to, extract into a folder he picks, and an install for an
 * APK the archive carries. Bab reads the archive itself; it is never handed to
 * another app unless he asks for that from the row's own menu.
 */
class ArchiveActivity : AppCompatActivity() {

    private lateinit var titleView: TextView
    private lateinit var summary: TextView
    private lateinit var entriesView: LinearLayout
    private lateinit var install: TextView
    private lateinit var where: TextView

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var archiveName = ""
    private var working: File? = null
    private var entries: List<Archives.Entry> = emptyList()
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        setContentView(R.layout.activity_archive)
        findViewById<ImageView>(R.id.back)?.setOnClickListener { finish() }
        findViewById<android.view.View>(R.id.backdrop)?.let {
            (it as BackdropView).refresh()
        }
        titleView = findViewById(R.id.title)
        summary = findViewById(R.id.summary)
        entriesView = findViewById(R.id.entries)
        install = findViewById(R.id.install)
        where = findViewById(R.id.where)

        archiveName = intent.getStringExtra("name") ?: "Archive"
        titleView.text = Urls.displayName(archiveName, null).ifEmpty { archiveName }
        where.text = "Files go to " + PublicStorage.whereNow(this)

        findViewById<TextView>(R.id.extract)?.setOnClickListener { chooseDestination() }
        install.setOnClickListener { installInside() }

        val target = intent.getStringExtra("target")
        val mime = intent.getStringExtra("mime")
        if (target.isNullOrEmpty()) {
            summary.text = "There is no file to open."
            return
        }
        summary.text = "Reading the archive"
        worker.execute { open(target, mime) }
    }

    override fun onDestroy() {
        super.onDestroy()
        worker.shutdownNow()
        try {
            working?.delete()
        } catch (e: Throwable) {
            // It will be cleaned with the cache.
        }
    }

    private fun open(target: String, mime: String?) {
        try {
            val local = if (target.startsWith("content://")) {
                val copy = File(cacheDir, "archive-" + System.currentTimeMillis() + endingFor(target, mime))
                contentResolver.openInputStream(Uri.parse(target))?.use { input ->
                    copy.outputStream().use { out -> input.copyTo(out, 128 * 1024) }
                } ?: throw IllegalStateException("The file could not be read")
                copy
            } else {
                File(target)
            }
            if (!local.exists()) throw IllegalStateException("The file is not there any more")
            working = local
            val listed = Archives.list(local)
            entries = listed
            val apk = Archives.apkEntry(listed)
            val files = listed.count { !it.isDirectory }
            val bytes = listed.sumOf { if (it.isDirectory) 0L else it.size.coerceAtLeast(0) }
            main.post {
                summary.text = files.toString() + " files" +
                    if (bytes > 0) "   ·   " + Archives.sizeText(bytes) else ""
                fill(listed)
                if (apk != null) {
                    install.visibility = View.VISIBLE
                    install.text = "Install " + Urls.readableName(File(apk.name).name)
                }
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "reading an archive", e)
            main.post {
                summary.text = "Bab could not read this archive"
                toast(e.message ?: "The archive could not be opened")
            }
        }
    }

    private fun endingFor(target: String, mime: String?): String {
        val name = Urls.readableName(target.substringAfterLast('/'))
        val dot = name.lastIndexOf('.')
        if (dot > 0) return name.substring(dot)
        return if ((mime ?: "").contains("rar")) ".rar" else ".zip"
    }

    /** One line per entry, the folder ones quiet, the files with their size. */
    private fun fill(list: List<Archives.Entry>) {
        entriesView.removeAllViews()
        if (list.isEmpty()) {
            entriesView.addView(line("Nothing inside", "", false))
            return
        }
        list.forEach { entry ->
            val name = Urls.readableName(entry.name)
            entriesView.addView(
                line(
                    if (entry.isDirectory) name.trimEnd('/') else File(name).name,
                    if (entry.isDirectory) name else Archives.sizeText(entry.size),
                    entry.isDirectory
                )
            )
        }
    }

    private fun line(text: String, sub: String, folder: Boolean): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.VERTICAL
        row.setPadding(dp(20), dp(9), dp(20), dp(9))
        val main = TextView(this)
        main.text = text
        main.setTextColor(getColor(if (folder) R.color.text_secondary else R.color.text_primary))
        main.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (folder) 12f else 14f)
        main.maxLines = 1
        main.ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        main.textDirection = View.TEXT_DIRECTION_LTR
        row.addView(main)
        if (sub.isNotEmpty() && !folder) {
            val second = TextView(this)
            second.text = sub
            second.setTextColor(getColor(R.color.text_secondary))
            second.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            row.addView(second)
        }
        return row
    }

    /** Extract into the folder downloads go to, or into a folder he picks. */
    private fun chooseDestination() {
        if (entries.isEmpty()) {
            toast("Nothing to extract yet")
            return
        }
        val sheet = Panel.sheet(this)
        sheet.title("Extract")
        sheet.row("Here", sub = PublicStorage.whereNow(this)) { extractTo(null) }
        sheet.row("A folder you pick", sub = "The system picker") { pickFolder.launch(null) }
        sheet.show()
    }

    private val pickFolder = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: Throwable) {
            // Reading and writing still work for this session.
        }
        extractTo(uri.toString())
    }

    private fun extractTo(tree: String?) {
        val source = working ?: return
        if (busy) return
        busy = true
        val folder = Urls.displayName(archiveName, null).substringBeforeLast('.').ifEmpty { "archive" }
        summary.text = "Extracting"
        worker.execute {
            var done = 0
            var failed = 0
            val root = File(cacheDir, "unpacked-" + System.currentTimeMillis())
            try {
                // Written to a plain folder first, then published one file at a time,
                // so a failure leaves nothing half visible in his Downloads. The
                // folders the archive carries are kept under the archive's name.
                Archives.extractTo(source, root) { _, _ -> }
                val out = ArrayList<File>()
                root.walkTopDown().forEach { file -> if (file.isFile) out.add(file) }
                out.forEach { file ->
                    val relative = file.relativeTo(root).path.replace('\\', '/')
                    val parent = relative.substringBeforeLast('/', "")
                    val subfolder = if (parent.isEmpty()) folder else folder + "/" + parent
                    val bytes = file.readBytes()
                    val type = PublicStorage.guessMime(file.name)
                    val saved = if (tree == null) {
                        PublicStorage.saveBytes(this, subfolder, file.name, type, bytes)
                    } else {
                        PublicStorage.saveBytesIntoTree(this, tree, subfolder, file.name, type, bytes)
                    }
                    if (saved == null) failed++ else done++
                    main.post { summary.text = "Extracting " + (done + failed) + " of " + out.size }
                }
            } catch (e: Throwable) {
                CrashLog.record(this, "extracting an archive", e)
                failed++
            } finally {
                try {
                    root.deleteRecursively()
                } catch (ignored: Throwable) {
                    // The cache is cleared by Android anyway.
                }
            }
            main.post {
                busy = false
                summary.text = if (failed == 0) {
                    done.toString() + " files extracted"
                } else {
                    done.toString() + " extracted, " + failed + " could not be"
                }
                toast(if (failed == 0) "Extracted to " + PublicStorage.whereNow(this) else "Some files could not be extracted")
            }
        }
    }

    /** The APK inside, unpacked to the cache and handed to the system installer. */
    private fun installInside() {
        val source = working ?: return
        val entry = Archives.apkEntry(entries) ?: return
        toast("Unpacking the app")
        worker.execute {
            try {
                val target = File(cacheDir, Urls.readableName(File(entry.name).name))
                if (!Archives.extractOne(source, entry, target)) throw IllegalStateException("The app could not be unpacked")
                val uri = FileProvider.getUriForFile(this, packageName + ".files", target)
                main.post {
                    val intent = Intent(Intent.ACTION_VIEW)
                    intent.setDataAndType(uri, "application/vnd.android.package-archive")
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        startActivity(intent)
                    } catch (e: Throwable) {
                        CrashLog.record(this, "opening the installer", e)
                        toast("This phone will not install from Bab")
                    }
                }
            } catch (e: Throwable) {
                CrashLog.record(this, "unpacking the app inside", e)
                main.post { toast(e.message ?: "The app could not be unpacked") }
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun toast(text: String) {
        Toast.makeText(this, Lang.t(text), Toast.LENGTH_SHORT).show()
    }
}
