package com.islamws.bab

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.webkit.WebView
import android.widget.EditText
import android.widget.TextView
import java.util.Locale

/**
 * Bab in Arabic. Most of Bab's words are written in the code rather than in
 * resource files, so instead of moving every line, the words are put into
 * Arabic where they reach the screen: each window is watched, and a label
 * whose English is in the dictionary (assets/lang/ar.tsv) is shown in Arabic.
 * Anything not in the dictionary stays as it was, so a missing line is
 * English, never blank or wrong. Pages in the browser are never touched.
 */
object Lang {

    const val PHONE = 0
    const val ENGLISH = 1
    const val ARABIC = 2

    private var words: Map<String, String> = emptyMap()
    @Volatile private var loaded = false
    private var appContext: Context? = null

    /** Lines with a number or a name in them, English pattern to Arabic. */
    private val patterns: List<Pair<Regex, String>> = listOf(
        Regex("^Download failed: (.+)$") to "التحميل فشل: $1",
        Regex("^Download finished: (.+)$") to "التحميل خلص: $1",
        Regex("^Extracting (.+)$") to "بيفك ضغط $1",
        Regex("^Closed the tabs in (.+)$") to "اتقفلت التبويبات في $1",
        Regex("^Trying again, attempt (\\d+)(.*)$") to "بيحاول تاني، محاولة $1$2",
        Regex("^Saved without sound: (.+)$") to "اتحفظ من غير صوت: $1",
        Regex("^Download all (\\d+)$") to "حمّل الكل $1",
        Regex("^Downloading (\\d+) files$") to "بيحمّل $1 ملف",
        Regex("^Removed (.+)$") to "اتشال $1",
        Regex("^Reopened (\\d+) tabs$") to "اترجّع $1 تبويب",
        Regex("^Cleared (.+) - trying again$") to "اتمسح $1 - بيحاول تاني",
        Regex("^Page (\\d+) of (\\d+)$") to "صفحة $1 من $2",
        Regex("^Nothing downloaded yet\\. Files Bab saves go to (.+)$") to "لسه مفيش تحميلات. الملفات اللي باب بيحفظها بتروح لـ $1",
        Regex("^Opening the PDF… (.+)$") to "بيفتح الـ PDF… $1",
        Regex("^Close all (\\d+)$") to "اقفل الكل $1",
        Regex("^(\\d+) requests$") to "$1 طلب",
        Regex("^(\\d+) since Bab started$") to "$1 من ساعة ما باب اشتغل",
        Regex("^about ([\\d.]+) (KB|MB|GB) \\(an estimate\\)$") to "حوالي $1 $2 (تقدير)",
        Regex("^Every (\\d+) days$") to "كل $1 أيام",
        Regex("^Could not fetch: (.+)$") to "مقدرتش أجيب: $1",
        Regex("^Closed (\\d+) old tabs? not opened for (\\d+) days$") to "اتقفل $1 من التبويبات اللي ما اتفتحتش من $2 يوم",
        Regex("^(\\d+) pages$") to "$1 صفحة",
        Regex("^Saved in (.*)$") to "اتحفظت في $1",
        Regex("^Reopen (\\d+)$") to "رجّع $1",
        Regex("^Close (\\d+) empty$") to "اقفل $1 فاضيين",
        Regex("^(.*?)(\\d+) open   ·   tap one to open it, pull down to spread them out$") to
            "$1$2 مفتوحين   ·   دوس على واحد تفتحه، واسحب لتحت عشان تفرّدهم",
        Regex("^Search for \"(.*)\"$") to "ابحث عن \"$1\"",
        Regex("^Switch to this open tab  ·  in (.*)$") to "روح للتبويب المفتوح ده  ·  في $1",
        Regex("^Switch to this open tab$") to "روح للتبويب المفتوح ده",
        Regex("^Tabs screen: (.*)$") to "شاشة التبويبات: $1",
        Regex("^Tabs: (.*)$") to "التبويبات: $1",
        Regex("^Opening the PDF… (\\d+)%$") to "بيفتح الـPDF… $1%",
        Regex("^Saved to (.*)$") to "اتحفظ في $1",
        Regex("^Moved to (.*)$") to "اتنقل لـ $1",
        Regex("^Files go to (.*)$") to "الملفات بتروح $1",
        Regex("^Extracted to (.*)$") to "اتفك الضغط في $1",
        Regex("^Sent to (.*)$") to "اتبعت لـ $1",
        Regex("^Text size on (.*)$") to "حجم الكلام في $1",
        Regex("^Desktop site on for (.*)$") to "نسخة الكمبيوتر شغالة لـ $1",
        Regex("^Mobile site back for (.*)$") to "نسخة الموبايل رجعت لـ $1",
        Regex("^Next tab: (.*)$") to "التبويب اللي بعده: $1",
        Regex("^Previous tab: (.*)$") to "التبويب اللي قبله: $1",
        Regex("^Space: (.*)$") to "المساحة: $1",
        Regex("^You are on: (.*)$") to "انت على: $1",
        Regex("^Storage: (.*)$") to "التخزين: $1",
        Regex("^There is no page (.*)$") to "مفيش صفحة $1",
        Regex("^\"(.*)\" is not in this document$") to "\"$1\" مش موجودة في المستند ده",
        Regex("^Downloading Bab 1\\.0\\.(\\d+)…$") to "بينزّل باب 1.0.$1…",
        Regex("^Update stopped: (.*)$") to "التحديث وقف: $1",
        Regex("^No tab matches \"(.*)\"$") to "مفيش تبويب فيه \"$1\"",
        Regex("^(\\d+) open$") to "$1 مفتوحين"
    )

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** Whether Bab's own words are shown in Arabic now. */
    fun arabic(): Boolean = when (Prefs.language) {
        ARABIC -> true
        ENGLISH -> false
        else -> Locale.getDefault().language == "ar"
    }

    private fun ensure() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            words = try {
                appContext?.assets?.open("lang/ar.tsv")?.bufferedReader(Charsets.UTF_8)?.use { parse(it.readText()) }
                    ?: emptyMap()
            } catch (e: Throwable) {
                emptyMap()
            }
            loaded = true
        }
    }

    /** The dictionary file: one "English<TAB>Arabic" a line. */
    fun parse(text: String): Map<String, String> {
        val out = HashMap<String, String>()
        text.lineSequence().forEach { line ->
            val tab = line.indexOf('\t')
            if (tab > 0 && tab < line.length - 1) out[line.substring(0, tab)] = line.substring(tab + 1)
        }
        return out
    }

    /** [english] in Arabic when Bab speaks Arabic and knows the line, else as it is. */
    fun t(english: String): String {
        if (!arabic()) return english
        ensure()
        return translate(english, words)
    }

    /** The plain rule, apart from the phone's settings, so it can be tested. */
    fun translate(english: String, dictionary: Map<String, String>): String {
        if (english.isBlank()) return english
        dictionary[english]?.let { return it }
        val trimmed = english.trim()
        if (trimmed != english) dictionary[trimmed]?.let { return english.replace(trimmed, it) }
        for ((pattern, arabic) in patterns) {
            val match = pattern.matchEntire(english) ?: continue
            var out = arabic
            for (i in match.groupValues.size - 1 downTo 1) out = out.replace("$" + i, match.groupValues[i])
            return out
        }
        return english
    }

    /** Puts every label under [view] into Arabic that the dictionary knows. */
    fun apply(view: View?) {
        if (view == null || !arabic()) return
        ensure()
        walk(view)
    }

    private fun walk(view: View) {
        if (view is WebView) return
        view.contentDescription?.toString()?.let { d ->
            val next = translate(d, words)
            if (next != d) view.contentDescription = next
        }
        if (view is TextView) {
            if (view !is EditText) {
                val text = view.text?.toString().orEmpty()
                val next = translate(text, words)
                if (next != text) view.text = next
            }
            view.hint?.toString()?.let { h ->
                val next = translate(h, words)
                if (next != h) view.hint = next
            }
        }
        if (view is ViewGroup) for (i in 0 until view.childCount) walk(view.getChildAt(i))
    }

    /**
     * Keeps a window in Arabic: whenever it lays itself out again, new labels
     * are put into Arabic too. A label already in Arabic is not in the
     * dictionary, so a pass that changes nothing triggers nothing.
     */
    fun watch(root: View?) {
        if (root == null || !arabic()) return
        if (root.getTag(R.id.lang_watch) != null) return
        root.setTag(R.id.lang_watch, true)
        apply(root)
        root.viewTreeObserver.addOnGlobalLayoutListener(ViewTreeObserver.OnGlobalLayoutListener { apply(root) })
    }

    /** The app's resources (Settings and Downloads) in the language he chose. */
    fun applyAppLocale() {
        try {
            val tags = when (Prefs.language) {
                ARABIC -> "ar"
                ENGLISH -> "en"
                else -> ""
            }
            androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
                androidx.core.os.LocaleListCompat.forLanguageTags(tags)
            )
        } catch (e: Throwable) {
            // The words stay in the phone's language.
        }
    }

    fun name(choice: Int): String = when (choice) {
        ARABIC -> "العربية"
        ENGLISH -> "English"
        else -> if (arabic()) "لغة الموبايل" else "Phone's language"
    }
}
