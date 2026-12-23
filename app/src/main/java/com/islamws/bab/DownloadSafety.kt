package com.islamws.bab

/**
 * Which downloads can run code, so the card that asks can say so plainly
 * before the file is saved. Bab has a strong downloader and can hand an APK
 * to the system installer, so a program arriving from a page is the one
 * download that deserves a warning every time, even when he has turned the
 * usual question off.
 *
 * This is a name-and-type check, not a virus scanner: it cannot tell a good
 * APK from a bad one. It only makes sure he knows the file is a program, and
 * that installing or running it is his decision, taken with open eyes.
 */
object DownloadSafety {

    enum class Kind {
        /** An Android package: installing it gives it a place on the phone. */
        ANDROID_PACKAGE,

        /** A program or installer for some computer or phone. */
        PROGRAM,

        /** A script: text a computer will obey when it is opened. */
        SCRIPT
    }

    data class Verdict(val kind: Kind, val extension: String)

    private val androidPackages = setOf("apk", "xapk", "apks", "aab", "apkm")
    private val programs = setOf(
        "exe", "msi", "com", "scr", "dll", "sys", "dex", "jar", "class",
        "dmg", "pkg", "ipa", "deb", "rpm", "appimage", "run", "bin", "elf",
        "ocx", "cpl", "gadget", "msp", "mst", "cab"
    )
    private val scripts = setOf(
        "bat", "cmd", "ps1", "psm1", "sh", "bash", "zsh", "vbs", "vbe",
        "jse", "wsf", "wsh", "hta", "reg", "scf", "lnk", "url", "workflow"
    )

    /**
     * The dangerous type of a file, from the name it will be saved under, the
     * address it comes from and the type the server claims, or null when it
     * is an ordinary file. The name is judged first because that is what he
     * will tap later; the server's claimed type is judged too, so a program
     * renamed to look like a picture is still called a program.
     */
    fun check(name: String?, url: String?, mime: String?): Verdict? {
        val fromName = extensionOf(name)
        kindOfExtension(fromName)?.let { return Verdict(it, fromName) }
        val fromUrl = extensionOf(urlPath(url))
        kindOfExtension(fromUrl)?.let { return Verdict(it, fromUrl) }
        return kindOfMime(mime)?.let { Verdict(it, fromName.ifEmpty { fromUrl }) }
    }

    fun isDangerous(name: String?, url: String?, mime: String?): Boolean =
        check(name, url, mime) != null

    /** The warning for the download card, in English and Arabic together. */
    fun warning(verdict: Verdict): String =
        warningEn(verdict) + "\n" + warningAr(verdict)

    fun warningEn(verdict: Verdict): String = when (verdict.kind) {
        Kind.ANDROID_PACKAGE ->
            "This is an Android app (." + verdict.extension + "). Only install it if you " +
                "trust where it came from: a bad app can steal accounts and files."
        Kind.PROGRAM ->
            "This file is a program" + extensionNote(verdict) + ". Only run it if you " +
                "trust where it came from."
        Kind.SCRIPT ->
            "This file is a script" + extensionNote(verdict) + ": a computer will obey " +
                "what is written in it. Only open it if you trust where it came from."
    }

    fun warningAr(verdict: Verdict): String = when (verdict.kind) {
        Kind.ANDROID_PACKAGE ->
            "ده تطبيق أندرويد (." + verdict.extension + "). ما تثبّتوش إلا لو واثق في " +
                "مصدره: التطبيق الخبيث ممكن يسرق حساباتك وملفاتك."
        Kind.PROGRAM ->
            "الملف ده برنامج" + extensionNoteAr(verdict) + ". ما تشغّلوش إلا لو واثق " +
                "في مصدره."
        Kind.SCRIPT ->
            "الملف ده سكريبت" + extensionNoteAr(verdict) + ": الكمبيوتر هينفّذ اللي " +
                "مكتوب فيه. ما تفتحوش إلا لو واثق في مصدره."
    }

    private fun extensionNote(verdict: Verdict): String =
        if (verdict.extension.isEmpty()) "" else " (." + verdict.extension + ")"

    private fun extensionNoteAr(verdict: Verdict): String =
        if (verdict.extension.isEmpty()) "" else " (." + verdict.extension + ")"

    private fun kindOfExtension(extension: String): Kind? = when (extension) {
        in androidPackages -> Kind.ANDROID_PACKAGE
        in programs -> Kind.PROGRAM
        in scripts -> Kind.SCRIPT
        else -> null
    }

    private fun kindOfMime(mime: String?): Kind? {
        val type = mime?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        return when (type) {
            "application/vnd.android.package-archive" -> Kind.ANDROID_PACKAGE
            "application/x-msdownload",
            "application/x-msdos-program",
            "application/vnd.microsoft.portable-executable",
            "application/x-executable",
            "application/x-mach-binary",
            "application/java-archive",
            "application/x-java-archive" -> Kind.PROGRAM
            "application/x-sh",
            "text/x-shellscript",
            "application/x-bat",
            "application/x-msdos-batch" -> Kind.SCRIPT
            else -> null
        }
    }

    /** The last ending of a name, lower case, or empty when it has none. */
    private fun extensionOf(name: String?): String {
        val clean = name?.trim().orEmpty()
        if (clean.isEmpty()) return ""
        val leaf = clean.substringAfterLast('/').substringAfterLast('\\')
        val dot = leaf.lastIndexOf('.')
        if (dot <= 0 || dot == leaf.length - 1) return ""
        val extension = leaf.substring(dot + 1).lowercase()
        // An ending with spaces or other marks in it is part of the name,
        // not an ending: "my file. final cut" is not a ". final cut" file.
        return if (extension.all { it.isLetterOrDigit() }) extension else ""
    }

    /** The path of an address, with the question and the fragment cut off. */
    private fun urlPath(url: String?): String {
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty()) return ""
        val noFragment = clean.substringBefore('#')
        val noQuery = noFragment.substringBefore('?')
        return percentDecode(noQuery)
    }

    /** Just enough decoding that "app%2Eapk" is read as the APK it is. */
    private fun percentDecode(text: String): String {
        if (!text.contains('%')) return text
        val out = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            val ch = text[index]
            if (ch == '%' && index + 2 < text.length) {
                val hex = text.substring(index + 1, index + 3)
                val value = hex.toIntOrNull(16)
                if (value != null) {
                    out.append(value.toChar())
                    index += 3
                    continue
                }
            }
            out.append(ch)
            index++
        }
        return out.toString()
    }
}
