package com.islamws.bab

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Stage 3: Bab's own download manager.
 *
 * A file is split into four ranges that download at the same time, written
 * straight into place, so stopping and starting again carries on where it
 * stopped instead of beginning the file again. Streams are fetched segment by
 * segment and joined into one file. Everything runs in a foreground service, so
 * it keeps going when the app is closed, and the notification carries the speed
 * and the time left.
 */
class DownloadService : Service() {

    companion object {
        const val ACTION_START = "com.islamws.bab.action.START"

        /** A five minute link on a long file needs a new one every few minutes. */
        const val MAX_RELINKS = 60
        const val ACTION_PAUSE = "com.islamws.bab.action.PAUSE"
        const val ACTION_RESUME = "com.islamws.bab.action.RESUME"
        const val ACTION_CANCEL = "com.islamws.bab.action.CANCEL"
        private const val ACTION_PAUSE_ALL = "com.islamws.bab.action.PAUSE_ALL"
        private const val ACTION_HIDE = "com.islamws.bab.action.HIDE_SHADE"
        private const val ACTION_RESUME_ALL = "com.islamws.bab.action.RESUME_ALL"
        const val EXTRA_ID = "job_id"

        private const val CHANNEL = "bab_downloads"
        private const val DONE_CHANNEL = "bab_downloads_done"
        private const val NOTIFICATION_ID = 41
        private const val FINISHED_BASE = 100
        private const val GROUP_SUMMARY = 42
        private const val GROUP_DONE = "bab_finished"
        private const val CONNECTIONS = 4
        private const val CHUNK = 64 * 1024

        /** Returns null when the download was handed to the service, or the
         *  reason it was not, so the caller can tell him instead of dying. */
        fun enqueue(
            ctx: Context,
            url: String,
            name: String,
            mime: String?,
            size: Long,
            referer: String? = null,
            agent: String? = null,
            cookie: String? = null,
            pageAgent: String? = null,
            remux: String? = null,
            category: String? = null,
            wifiOnly: Boolean = false,
            scheduleAt: Long = 0L
        ): String? {
            var id = -1L
            try {
                val db = Db.get(ctx)
                db.ensureJobTables()
                // The name on disk is decided here, once, so a queued job can
                // never carry an encoded name or a missing ending into the file.
                val disk = Urls.diskName(name, url, mime)
                id = db.addJob(url, disk, mime, size, referer, agent, cookie, pageAgent, remux, category, wifiOnly)
            } catch (e: Throwable) {
                CrashLog.record(ctx, "recording the download", e)
                return "Bab could not record the download: " + (e.message ?: e.javaClass.simpleName)
            }
            // "Download later" from the card: the row waits, paused, and the
            // same alarm that serves scheduled downloads starts it.
            if (scheduleAt > System.currentTimeMillis()) {
                return try {
                    val db = Db.get(ctx)
                    db.setJobStatus(id, Jobs.PAUSED)
                    Schedules.put(ctx, Schedules.Item(scheduleAt, Schedules.KIND_JOB, id, name))
                    Scheduler.reschedule(ctx)
                    null
                } catch (e: Throwable) {
                    CrashLog.record(ctx, "scheduling the download", e)
                    "Bab could not schedule the download: " + (e.message ?: e.javaClass.simpleName)
                }
            }
            return try {
                val intent = Intent(ctx, DownloadService::class.java)
                    .setAction(ACTION_START)
                    .putExtra(EXTRA_ID, id)
                start(ctx, intent)
                null
            } catch (e: Throwable) {
                CrashLog.record(ctx, "starting the download service", e)
                try {
                    Db.get(ctx).setJobStatus(id, Jobs.FAILED, e.message ?: "The service would not start")
                } catch (ignored: Throwable) {
                    // Nothing more to do.
                }
                "Bab could not start the download: " + (e.message ?: e.javaClass.simpleName)
            }
        }

        fun pause(ctx: Context, id: Long) = start(ctx, action(ctx, ACTION_PAUSE, id))

        fun pauseAll(ctx: Context) {
            try {
                start(ctx, Intent(ctx, DownloadService::class.java).setAction(ACTION_PAUSE_ALL))
            } catch (e: Throwable) {
                // The list shows the truth either way.
            }
        }

        fun resumeAll(ctx: Context) {
            try {
                start(ctx, Intent(ctx, DownloadService::class.java).setAction(ACTION_RESUME_ALL))
            } catch (e: Throwable) {
                // Nothing to do.
            }
        }
        fun resume(ctx: Context, id: Long) = start(ctx, action(ctx, ACTION_RESUME, id))
        fun cancel(ctx: Context, id: Long) = start(ctx, action(ctx, ACTION_CANCEL, id))

        /** How many connections the running job settled on, or 0 if unknown. */
        @Volatile
        private var running: DownloadService? = null

        fun connectionsFor(id: Long): Int = running?.connections?.get(id) ?: 0

        /** Why a download is on one connection, when the server or his setting decided it. */
        fun whyOne(id: Long): String? = running?.onlyOne?.get(id)

        /** Called when Bab is opened or the phone starts: pick up where we left off. */
        fun resumeAnythingPending(ctx: Context) {
            try {
                val db = Db.get(ctx)
                val left = db.recoverRunning()
                // Nothing of Bab was running: the phone ended it mid-download.
                if (running == null) MakerStop.noticed(ctx, left)
                if (db.hasQueued()) start(ctx, Intent(ctx, DownloadService::class.java).setAction(ACTION_START))
            } catch (e: Throwable) {
                // Nothing queued, or the system would not let us start.
            }
        }

        private fun action(ctx: Context, what: String, id: Long): Intent =
            Intent(ctx, DownloadService::class.java).setAction(what).putExtra(EXTRA_ID, id)

        private fun start(ctx: Context, intent: Intent) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(intent)
            } else {
                ctx.startService(intent)
            }
        }
    }

    private lateinit var db: Db
    private val connections = java.util.concurrent.ConcurrentHashMap<Long, Int>()

    /** Why a job stays on one connection ([JobText.OneWhy]); none while it may still grow. */
    private val onlyOne = java.util.concurrent.ConcurrentHashMap<Long, String>()

    /** How many connections each job really opened, so the row cannot claim one. */
    private val opened = java.util.concurrent.ConcurrentHashMap<Long, AtomicInteger>()

    /** Jobs the stall watchdog stopped, whose bytes are kept for a resume. */
    private val stalledJobs = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()

    /**
     * More than one download can run at once, so nothing may live on the service
     * itself: which job this thread is running, whether that job was paused or
     * cancelled, and the connections it opened are all per job.
     */
    private val jobIdThread = ThreadLocal<Long>()

    /** The job this thread is running, or -1 when it is running none. */
    /** Jobs that have already asked the page for their own address. */
    private val minted = java.util.concurrent.ConcurrentHashMap<Long, Boolean>()

    /** How many fresh addresses a job needed, for the finished row. */
    private val relinkCount = java.util.concurrent.ConcurrentHashMap<Long, Int>()

    /** Whether the muxer joined a separate sound track, which makes it an mp4. */
    private val joinedAudio = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Whether the file came down one stream or several. */
    private val streamCount = java.util.concurrent.ConcurrentHashMap<Long, Int>()

    private var runningJob: Long
        get() = jobIdThread.get() ?: -1L
        set(value) {
            if (value < 0) jobIdThread.remove() else jobIdThread.set(value)
        }
    private val pausedJobs = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()
    private val cancelledJobs = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()
    private val live = java.util.concurrent.ConcurrentHashMap<Long, MutableList<HttpURLConnection>>()
    private val workers = java.util.concurrent.CopyOnWriteArrayList<Thread>()
    private val aliveWorkers = java.util.concurrent.atomic.AtomicInteger(0)
    private val offsets = java.util.concurrent.ConcurrentHashMap<Long, () -> Unit>()

    /** Whether the job this thread is running has been paused. */
    /**
     * Pause and cancel are asked about the job in hand. The old form asked about
     * "the running job", a single field that the last worker to start had
     * overwritten - which is why a paused or cancelled download kept going.
     */
    private fun paused(id: Long): Boolean = pausedJobs.contains(id)

    /** Whether the job this thread is running has been cancelled. */
    private fun cancelled(id: Long): Boolean = cancelledJobs.contains(id)

    /** How many connections the running job settled on, for the list to show. */
    private fun connectionsFor(job: Job, total: Long): Int =
        ServerMemory.capFor(
            Prefs.serverCaps, Urls.host(job.url),
            Pieces.connectionsFor(Prefs.connections, total)
        )

    /** A host throttled a crowd: remember it, so the next file starts gentler. */
    private fun rememberThrottle(job: Job, connections: Int) {
        try {
            Prefs.serverCaps = ServerMemory.afterRefusal(Prefs.serverCaps, Urls.host(job.url), connections)
        } catch (e: Throwable) {
            // Forgetting is only a slower lesson next time.
        }
    }

    /** Set when a stream's sound could not be joined to its picture. */
    private val soundlessThread = ThreadLocal<Boolean>()

    /** Why a join did not happen, in his words, for the row. */
    private val soundlessReason = ThreadLocal<String?>()

    private fun isSoundless(): Boolean = soundlessThread.get() ?: false

    private fun markSoundless(reason: String?) {
        soundlessThread.set(true)
        if (reason == null)  else soundlessReason.set(reason)
    }

    private fun clearSoundless() {
        soundlessThread.remove()
        
    }

    /** Writes this job's offsets to disk; used by the monitor and on the way out. */
    private fun saveOffsets(id: Long, block: (() -> Unit)?) {
        if (block == null) offsets.remove(id) else offsets[id] = block
    }

    private fun saveOffsetsNow(id: Long) {
        try {
            offsets[id]?.invoke()
        } catch (e: Throwable) {
            // It will be saved again a moment later.
        }
    }

    private class ThrottledException(val waitSeconds: Long) : Exception("The server asked Bab to slow down")


    private class NoRangesException : Exception("The server does not serve pieces")

    /** The server's file is no longer the one this download began. */
    private class ChangedException : Exception("The file changed on the server")

    /**
     * Notes what the server says the file is, the first time. When [check] is
     * set (the first answer after carrying on from an earlier run) it is
     * cleared and the answer is compared with what was noted then.
     */
    private fun fileChanged(job: Job, connection: HttpURLConnection, check: java.util.concurrent.atomic.AtomicBoolean): Boolean {
        val now = Validators.Seen(connection.getHeaderField("ETag"), connection.getHeaderField("Last-Modified"))
        if (now.empty) return false
        val before = Validators.get(this, job.id)
        if (before == null) {
            Validators.save(this, job.id, now)
            return false
        }
        if (!check.compareAndSet(true, false)) return false
        return Validators.changed(before, now)
    }

    /** A plain no from the server: no retry and no cutting will change it. */
    private class RefusedException(val code: Int) : Exception("The server answered " + code)

    override fun onCreate() {
        super.onCreate()
        try {
            Agents.remember(android.webkit.WebSettings.getDefaultUserAgent(this))
        } catch (ignored: Throwable) {
            // The remembered or stored name still stands.
        }
        listenForWifi()
        try {
            setup()
        } catch (e: Throwable) {
            CrashLog.record(this, "preparing the download service", e)
            stopSelf()
        }
    }

    private fun setup() {
        Prefs.init(this)
        db = Db.get(this)
        running = this
        // A job still marked running here belongs to a process that died.
        MakerStop.noticed(this, db.recoverRunning())
        createChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        // Keep the offsets of whatever was in flight, so the next start carries
        // on instead of beginning the file again.
        // Every job that was in flight, not just one.
        try {
            offsets.values.toList().forEach { save -> save() }
        } catch (e: Throwable) {
            // ignore
        }
        offsets.clear()
        Awake.letGo()
        if (running === this) running = null
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return try {
            handleCommand(intent)
        } catch (e: Throwable) {
            CrashLog.record(this, "handling a download command", e)
            START_NOT_STICKY
        }
    }

    private fun handleCommand(intent: Intent?): Int {
        val action = intent?.action ?: ACTION_START
        val id = intent?.getLongExtra(EXTRA_ID, -1L) ?: -1L
        when (action) {
            ACTION_PAUSE -> {
                if (id > 0) {
                    pausedJobs.add(id)
                    db.setJobStatus(id, Jobs.PAUSED)
                    dropConnections(id)
                    // One row, not two: the progress notification goes before the
                    // paused one appears, because its speed and estimate are the
                    // evidence he reads.
                    clearProgress()
                    pausedNote(db.job(id), false)
                }
            }

            ACTION_RESUME -> {
                if (id > 0) {
                    pausedJobs.remove(id)
                    cancelledJobs.remove(id)
                    db.setJobStatus(id, Jobs.QUEUED)
                    clearPaused()
                    ensureRunning()
                }
            }

            ACTION_PAUSE_ALL -> {
                // Everything that is going stops, and nothing new starts. Nothing
                // is deleted: every file stays where it is, ready to resume.
                db.jobs().filter { it.status == Jobs.RUNNING }.forEach { pausedJobs.add(it.id) }
                db.pauseAll()
                dropConnections(-1L)
                clearProgress()
                pausedNote(null, true)
            }

            ACTION_RESUME_ALL -> {
                pausedJobs.clear()
                db.requeuePaused()
                clearPaused()
                ensureRunning()
            }

            ACTION_CANCEL -> {
                if (id > 0) {
                    cancelledJobs.add(id)
                    dropConnections(id)
                    db.deleteJob(id)
                    try {
                        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        manager.cancel(NOTIFICATION_ID)
                        manager.cancel(NOTIFICATION_ID + 1)
                        manager.cancel(FINISHED_BASE + id.toInt())
                    } catch (e: Throwable) {
                        // Nothing left to clear.
                    }
                }
            }

            else -> ensureRunning(urgent = id > 0)
        }
        return START_NOT_STICKY
    }

    /**
     * Starts as many download threads as he allows, up to the number of jobs
     * waiting. A thread takes one job at a time and stops when the queue is
     * empty; the service stops itself when the last one is done.
     */
    private fun ensureRunning(urgent: Boolean = false) {
        // A page hands out an address that lives for minutes, so a job that has
        // just been created cannot wait behind another one: it gets one thread
        // of its own straight away.
        val allowed = Prefs.maxConcurrent.coerceIn(1, 4) + if (urgent) 1 else 0
        synchronized(workers) {
            workers.removeAll { !it.isAlive }
            // Only when no thread of ours is alive: a job that is really running
            // is left alone, because a long stream piece can go a while without
            // writing progress.
            if (workers.isEmpty()) {
                try {
                    db.resetStaleRunning(90_000L)
                } catch (e: Throwable) {
                    // Nothing to heal.
                }
            }
            val room = allowed - workers.size
            if (room <= 0) return
            foreground(getString(R.string.app_name), "Starting")
            repeat(room) {
                val thread = Thread {
                    aliveWorkers.incrementAndGet()
                    try {
                        while (true) {
                            if (holdForWifi()) {
                                try {
                                    Thread.sleep(2000L)
                                } catch (ignored: InterruptedException) {
                                    break
                                }
                                continue
                            }
                            val job = claim()
                            if (job == null) {
                                // Nothing to take this moment. If something is
                                // waiting, this thread stays for it rather than
                                // letting the service stop and strand the row.
                                if (!waiting()) break
                                try {
                                    Thread.sleep(300L)
                                } catch (ignored: InterruptedException) {
                                    break
                                }
                                continue
                            }
                            runningJob = job.id
                            pausedJobs.remove(job.id)
                            cancelledJobs.remove(job.id)
                            try {
                                runJob(job)
                            } finally {
                                runningJob = -1L
                                connections.remove(job.id)
                                onlyOne.remove(job.id)
                                opened.remove(job.id)
                                // Whatever this job did, the queue moves on: a
                                // slot held by a job that has ended is a queue
                                // that never starts the next file.
                                if (waiting()) ensureRunning()
                            }
                        }
                    } catch (e: Throwable) {
                        // A download thread that dies takes the whole app with it,
                        // so it is caught here and the reason is kept for Settings.
                        CrashLog.record(this, "the download queue", e)
                    } finally {
                        runningJob = -1L
                        val left = aliveWorkers.decrementAndGet()
                        workers.remove(Thread.currentThread())
                        if (waiting()) {
                            // Something is still waiting, so a thread is needed:
                            // stopping here is what left a row at "waiting for the
                            // next free slot" with nothing running.
                            ensureRunning()
                        } else if (left <= 0) {
                            stopForegroundCompat()
                            stopSelf()
                        }
                    }
                }
                workers.add(thread)
                thread.start()
            }
        }
    }

    /**
     * One job, taken by one thread only. Reading the next queued job and marking
     * it running happen together, so two threads cannot take the same file.
     */
    private fun claim(): Job? = DownloadQueue.claim(db, Wifi.onWifi(this))

    /**
     * Wi-Fi only: a download waits rather than starting on mobile data, and the
     * row says what it is waiting for instead of looking stalled.
     */
    private fun holdForWifi(): Boolean {
        if (!Prefs.wifiOnly) return false
        if (!Wifi.holds(true, Wifi.onWifi(this))) return false
        try {
            db.jobs().filter { it.status == Jobs.QUEUED && it.error != Wifi.WAITING }
                .forEach { db.setJobStatus(it.id, Jobs.QUEUED, Wifi.WAITING) }
        } catch (e: Throwable) {
            // The row keeps its old line; the download still waits.
        }
        return true
    }

    /** Wi-Fi coming back is the only thing that reopens the gate. */
    private fun listenForWifi() {
        try {
            val manager = getSystemService(android.net.ConnectivityManager::class.java) ?: return
            manager.registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    // Wi-Fi back: the general gate and any per-file Wi-Fi
                    // files can go now.
                    ensureRunning()
                }

                override fun onCapabilitiesChanged(
                    network: android.net.Network,
                    caps: android.net.NetworkCapabilities
                ) {
                    if (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)) {
                        ensureRunning()
                    }
                }
            })
        } catch (e: Throwable) {
            CrashLog.record(this, "watching for Wi-Fi", e)
        }
    }

    /** Whether a job is still waiting for a thread. */
    private fun waiting(): Boolean = try {
        // Only a job that could actually be claimed counts: a Wi-Fi-only
        // file on mobile data waits for the network callback, not a thread.
        val onWifi = Wifi.onWifi(this)
        if (Prefs.wifiOnly && !onWifi) false
        else db.jobs().any { it.status == Jobs.QUEUED && (onWifi || !it.wifiOnly) }
    } catch (e: Throwable) {
        false
    }

    /**
     * Runs one job, and tries again a capped number of times when the failure
     * was the kind that passes - a busy server, a dropped connection, a timeout.
     * A failure that will not pass keeps its reason and stops.
     */
    private fun runJob(job: Job) {
        // Held only when he asked for it; a hold taken before the setting
        // changed is still let go, because the count does not look at it.
        val held = Prefs.keepAwake
        if (held) Awake.hold(this)
        try {
            runJobTries(job)
        } finally {
            if (held) Awake.release()
        }
    }

    private fun runJobTries(job: Job) {
        var attempt = 0
        while (true) {
            try {
                runJobInner(job)
            } catch (e: Throwable) {
                CrashLog.record(this, "running a download", e)
                try {
                    db.setJobStatus(job.id, Jobs.FAILED, e.message ?: e.javaClass.simpleName)
                } catch (ignored: Throwable) {
                    // Nothing left to record it in.
                }
            }
            val after = db.job(job.id) ?: return
            if (after.status != Jobs.FAILED) return
            if (!Retry.shouldTryAgain(after.error, attempt)) return
            attempt++
            try {
                db.setJobStatus(job.id, Jobs.QUEUED, "Trying again, attempt " + (attempt + 1))
                Thread.sleep(1500L * attempt)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                return
            }
            val again = db.job(job.id) ?: return
            if (again.status != Jobs.QUEUED) return
        }
    }

    private fun runJobInner(job: Job) {
        db.setJobStatus(job.id, Jobs.RUNNING)
        val folder = File(getExternalFilesDir(null) ?: filesDir, "downloads")
        if (!folder.exists()) folder.mkdirs()
        val temp = File(folder, "${job.id}-${job.name}")

        clearSoundless()
        joinedAudio.set(false)
        
        // A retry reuses the row: it starts the page's way again, unless this
        // host is known to serve only the plain way.
        plainJobs.remove(job.id)
        plainTried.remove(job.id)
        startPlainIfKnown(job)
        val ok = try {
            if (LinkSniffer.isStream(job.url)) downloadStream(job, temp) else downloadFile(job, temp)
        } catch (e: Exception) {
            db.setJobStatus(
                job.id, Jobs.FAILED,
                if (StorageGuard.isStorage(e, temp.parentFile)) StorageGuard.note(e, temp.parentFile)
                else e.message ?: "The download stopped"
            )
            false
        }

        if (cancelled(job.id)) {
            // A job stopped for silence keeps what it already has, so asking
            // again carries on instead of starting from nothing.
            if (!stalledJobs.remove(job.id)) temp.delete()
            return
        }
        if (paused(job.id)) {
            db.setJobStatus(job.id, Jobs.PAUSED)
            return
        }
        if (!ok) {
            if (db.job(job.id)?.status != Jobs.FAILED) {
                db.setJobStatus(job.id, Jobs.FAILED, "The server did not send the file")
            }
            return
        }
        if (!temp.exists() || temp.length() <= 0L) {
            // An empty file in the gallery looks like his content and is not.
            db.setJobStatus(job.id, Jobs.FAILED, "Nothing arrived, so nothing was saved")
            return
        }
        // A job that wants only the sound of a post: the track inside the film
        // is copied out as it is, so what he gets is the post's own audio and
        // never a second encode of it.
        if (job.remux == Remux.SOUND) {
            val sound = File(temp.parentFile, temp.name + ".m4a")
            val taken = Remux.sound(temp, sound)
            temp.delete()
            if (!taken) {
                db.setJobStatus(job.id, Jobs.FAILED, Remux.FAILED_NOTE)
                return
            }
            val name = Urls.withEnding(job.name, "m4a")
            // Measured before the file is handed on: saving it takes the file
            // away, and a row that reads its length afterwards reads zero.
            val finished = sound.length()
            Fingerprint.sha256(sound)?.let { db.setJobSha256(job.id, it) }
            db.setJobNameMime(job.id, name, "audio/mp4")
            val uri = publish(job.copy(name = name, mime = "audio/mp4"), sound)
            db.setJobTarget(job.id, uri)
            db.setJobProgress(job.id, finished, finished)
            db.setJobStatus(job.id, Jobs.DONE, howItCame(job))
            // The address is not remembered as a finished file: what he saved is
            // the sound out of it, so the film itself is still his to download.
            notifyFinished(job)
            afterDone(job)
            return
        }
        // A joined stream is a video file, not a playlist: a picture-only HLS
        // stream is a .ts, and one the muxer joined with its sound is an .mp4.
        val saved = if (LinkSniffer.isStream(job.url)) {
            val joined = joinedAudio.get()
            val name = Urls.withEnding(job.name, if (joined) "mp4" else "ts")
            val mime = if (joined) "video/mp4" else "video/mp2t"
            db.setJobNameMime(job.id, name, mime)
            job.copy(name = name, mime = mime)
        } else {
            job
        }
        // Measured before the file is handed on: saving it takes the file away,
        // and a row that reads its length afterwards reads zero, which is how a
        // finished download came to say "0% | Completed".
        val finished = temp.length()
        Fingerprint.sha256(temp)?.let { db.setJobSha256(job.id, it) }
        val uri = publish(saved, temp)
        db.setJobTarget(job.id, uri)
        db.setJobProgress(job.id, finished, finished)
        db.setJobStatus(
            job.id,
            Jobs.DONE,
            if (isSoundless()) {
                "Saved without sound: " + (soundlessReason.get() ?: "the sound track could not be joined")
            } else {
                howItCame(job)
            }
        )
        Prefs.rememberFinished(job.url)
        notifyFinished(job)
        afterDone(job)
    }

    /**
     * A finished download: its check is no longer needed, and when he asked
     * for it the row leaves the list. The file itself stays where it went.
     */
    private fun afterDone(job: Job) {
        Validators.clear(this, job.id)
        StreamClip.clear(this, job.id)
        if (Prefs.removeFinished) {
            try {
                db.deleteJob(job.id)
            } catch (e: Throwable) {
                CrashLog.record(this, "taking a finished download off the list", e)
            }
        }
    }

    // ------------------------------------------------------------- a plain file

    private fun downloadFile(
        job: Job,
        temp: File,
        allowSingle: Boolean = true,
        relinks: Int = 0
    ): Boolean {
        if (job.agent.isNullOrBlank()) return noNameToAskWith(job)
        // The tap's own answer, still open: its bytes are this file. Nothing
        // is asked again, not even to mint a fresh link first.
        if (relinks == 0) {
            Handoff.take(job.url)?.let { live ->
                minted[job.id] = true
                val total = if (live.size > 0) live.size else job.total
                if (total != job.total) db.setJobProgress(job.id, 0L, total)
                return downloadWhole(job.copy(total = total), temp, handoff = live)
            }
        }
        val ready = mintFirst(job)
        if (ready.url != job.url) {
            // Another address may be another server, with its own way of
            // naming the file: nothing to compare against.
            Validators.clear(this, job.id)
            // A new address for the same file: the offsets already written stay,
            // and are only thrown away if the size says it is another file.
            if (ready.total > 0 && job.total > 0 && ready.total != job.total) {
                db.saveParts(job.id, emptyList())
            }
            return downloadFile(ready, temp, allowSingle, relinks)
        }
        relinkCount[job.id] = relinks
        // The size is not always known when the file is queued: a link tapped
        // in the browser rarely carries one. One byte is asked for, and the
        // answer says both how big the file is and whether the server serves
        // pieces - which is what decides between one connection and several.
        // A server that will not serve pieces is still downloaded, on one.
        val total = job.total
        if (total <= 0) {
            val sized = sizeFirst(job)
            if (sized.pieces && sized.total > 0) {
                db.setJobProgress(job.id, 0L, sized.total)
                return downloadFile(job.copy(total = sized.total), temp, allowSingle, relinks)
            }
            if (!sized.pieces) onlyOne[job.id] = JobText.OneWhy.NO_PIECES
            return downloadWhole(job.copy(total = sized.total), temp)
        }

        // One connection to begin with, whatever he allows: a host that refuses
        // a crowd serves one browser, and a working slow download beats a fast
        // refused one. More connections join only after a range has arrived.
        val wanted = connectionsFor(job, total)
        connections[job.id] = 1
        val couldHave = Pieces.connectionsFor(Prefs.connections, total)
        when {
            wanted > 1 -> if (allowSingle) onlyOne.remove(job.id)
            Prefs.connections == 1 -> onlyOne[job.id] = JobText.OneWhy.SETTING
            couldHave > 1 -> onlyOne[job.id] = JobText.OneWhy.REMEMBERED
            else -> onlyOne.remove(job.id) // a small file: one is all it needs
        }
        val stored = db.parts(job.id).map { Piece(it.idx, it.start, it.end, it.done) }
        val pieces = ArrayList<Piece>()
        if (stored.isNotEmpty()) {
            pieces.addAll(stored)
        } else {
            pieces.add(Piece(0, 0, total - 1, 0))
            // A new start: what an earlier file under this row said is not this one.
            Validators.clear(this, job.id)
        }

        // Room for what is still to come, checked now rather than found out
        // when the phone fills up halfway.
        val stillToCome = Space.needed(total, pieces.sumOf { it.done })
        val free = try {
            (temp.parentFile ?: filesDir).usableSpace
        } catch (e: Throwable) {
            -1L
        }
        if (!Space.enough(free, stillToCome)) {
            db.setJobStatus(job.id, Jobs.FAILED, Space.note(free, stillToCome))
            return false
        }

        val file = RandomAccessFile(temp, "rw")
        file.setLength(total)
        val done = AtomicLong(pieces.sumOf { it.done })
        val lock = Any()
        // Moved whenever a byte arrives, from any piece: a job is alive while any
        // of its connections is still delivering, however slowly.
        val activity = AtomicLong(System.currentTimeMillis())
        val queue = java.util.concurrent.LinkedBlockingQueue<Piece>()
        pieces.forEach { queue.put(it) }
        val outstanding = AtomicInteger(pieces.size)
        val nextIndex = AtomicInteger((pieces.maxOfOrNull { it.idx } ?: 0) + 1)
        val splits = AtomicInteger(0)
        val steals = AtomicInteger(0)
        // Pieces a worker is fetching right now: the ones an idle worker may
        // steal the second half of.
        val active = java.util.Collections.synchronizedSet(HashSet<Piece>())
        val refusals = AtomicInteger(0)
        val expanded = java.util.concurrent.atomic.AtomicBoolean(pieces.size > 1)
        val stopAll = java.util.concurrent.atomic.AtomicBoolean(false)
        val all = java.util.Collections.synchronizedList(ArrayList<Piece>())
        all.addAll(pieces)
        var failed = false
        var noRanges = false
        var refused = false
        var changedOnServer = false
        var storageError: Throwable? = null
        // Carrying on from an earlier run: the first answer says whether the
        // file is still the one begun. Within one run nothing is compared, as
        // a site's servers may each describe the same file a little differently.
        val resumeCheck = java.util.concurrent.atomic.AtomicBoolean(pieces.any { it.done > 0 })
        // One count per worker thread: each counts down as it ends, so the
        // wait below is over only when every connection is.
        val workers = wanted.coerceAtLeast(1)
        val latch = CountDownLatch(workers)
        // What is written down as arrived is only what is surely on the disk:
        // the offsets are read first, the file is flushed, and only then are
        // they saved. A phone that dies in between loses a moment, never
        // claims bytes it does not have.
        saveOffsets(job.id) {
            val snapshot = synchronized(all) { all.map { it.toPart() } }
            try {
                file.fd.sync()
            } catch (e: Throwable) {
                // Saved anyway: the next pass flushes again.
            }
            db.saveParts(job.id, snapshot)
        }
        val monitor = startMonitor(job, done, total, activity) {
            synchronized(all) { all.map { ShadeCard.Bit(it.start, it.length, it.done) } }
        }

        repeat(workers) { _ ->
            Thread {
                // Where this connection's last short answer began, and its bytes.
                var brokeOff: Pair<Long, ByteArray>? = null
                // Whether this connection has had bytes, and how often in a row
                // it has been told to slow down since.
                var worked = false
                var throttledInRow = 0
                try {
                    while (!paused(job.id) && !cancelled(job.id) && !stopAll.get()) {
                        var piece = queue.poll(200, java.util.concurrent.TimeUnit.MILLISECONDS)
                        if (piece == null) {
                            if (outstanding.get() <= 0) break
                            // Nothing queued but work remains: this connection
                            // is idle while another crawls. Steal the second
                            // half of the largest piece still being fetched,
                            // the way a desktop manager keeps every connection
                            // busy to the end. Only once ranges are proven.
                            if (expanded.get() && steals.get() < Pieces.MAX_STEALS) {
                                val stolen = synchronized(lock) {
                                    val victim = Pieces.largestStealable(active.toList())
                                    val tail = victim?.let {
                                        Pieces.steal(it, nextIndex.getAndIncrement())
                                    }
                                    if (tail != null) {
                                        steals.incrementAndGet()
                                        all.add(tail)
                                        outstanding.incrementAndGet()
                                    }
                                    tail
                                }
                                if (stolen != null) piece = stolen else continue
                            } else continue
                        }
                        active.add(piece)
                        var idle = 0
                        while (!piece.finished && !paused(job.id) && !cancelled(job.id) && !stopAll.get()) {
                            val from = piece.from
                            val before = piece.done
                            var connection: HttpURLConnection? = null
                            var rangesGone = false
                            try {
                                connection = open(job, "bytes=$from-${piece.end}")
                                track(job.id, connection)
                                connection.connect()
                                val code = connection.responseCode
                                if (code == 429 || code == 503) {
                                    throttledInRow++
                                    val named = connection.getHeaderField("Retry-After")?.trim()?.toLongOrNull()
                                    if (ShortAnswer.countsAsLimit(worked, throttledInRow)) {
                                        rememberThrottle(job, connections[job.id] ?: wanted)
                                        throw ThrottledException((named ?: 3L).coerceIn(1L, 30L))
                                    }
                                    // It worked a moment ago: the server may still
                                    // count the connection just lost. Ask again soon,
                                    // and do not learn a lower limit from it.
                                    throw ThrottledException((named ?: throttledInRow.toLong()).coerceIn(1L, 5L))
                                }
                                if (code == 200 && from > 0) {
                                    // The server ignored the range and started
                                    // again from the top: ranges are not served.
                                    throw NoRangesException()
                                }
                                if (code !in 200..299) {
                                    if (recoverable(code)) refused = true
                                    db.setJobRequest(
                                        job.id,
                                        Urls.encodedRequest(job.url),
                                        code,
                                        bodyStart(connection),
                                        summary(job, "bytes=$from-${piece.end}")
                                    )
                                    // A refused or expired address is not a
                                    // failure while the page can hand out a new
                                    // one: the row stays on Downloading.
                                    throw RefusedException(code)
                                }
                                db.setJobRequest(
                                    job.id, Urls.encodedRequest(job.url), code, null,
                                    summary(job, "bytes=$from-${piece.end}")
                                )
                                if (fileChanged(job, connection, resumeCheck)) throw ChangedException()
                                rememberPlainWorked(job)
                                if (looksLikeAPage(connection.contentType)) {
                                    db.setJobStatus(
                                        job.id, Jobs.FAILED,
                                        "The server sent a page instead of the file, so Bab did not save it"
                                    )
                                    throw RefusedException(code)
                                }
                                // A thief may have shortened this piece
                                // while a read was in flight: never write
                                // past its new end, or the tail would be
                                // counted twice.
                                fun put(bytes: ByteArray, count: Int): Int {
                                    val written = synchronized(lock) {
                                        val room = piece.remaining
                                        val fits = minOf(count.toLong(), room).toInt()
                                        if (fits > 0) {
                                            try {
                                                file.seek(piece.from)
                                                file.write(bytes, 0, fits)
                                            } catch (e: java.io.IOException) {
                                                throw StorageGuard.StorageException(e)
                                            }
                                        }
                                        fits
                                    }
                                    piece.done += written
                                    done.addAndGet(written.toLong())
                                    if (written > 0) {
                                        worked = true
                                        throttledInRow = 0
                                    }
                                    return written
                                }
                                // The start of the answer is held until more of
                                // it has come: a server's message under the file's
                                // headers must never end up in the file.
                                val headFrom = piece.from
                                val headWanted = minOf(ShortAnswer.HOLD.toLong(), piece.remaining).toInt()
                                val head = java.io.ByteArrayOutputStream()
                                var proven = headWanted <= 0
                                try {
                                connection.inputStream.use { input ->
                                    val buffer = ByteArray(CHUNK)
                                    while (Transfer.continues(
                                            paused(job.id), cancelled(job.id), stopAll.get()
                                        )
                                    ) {
                                        val read = input.read(buffer)
                                        if (read <= 0) break
                                        SpeedLimit.account(read, job.id)
                                        activity.set(System.currentTimeMillis())
                                        if (!proven) {
                                            head.write(buffer, 0, read)
                                            if (head.size() < headWanted) continue
                                            proven = true
                                            brokeOff = null
                                            val held = head.toByteArray()
                                            head.reset()
                                            if (put(held, held.size) < held.size) break
                                        } else {
                                            val written = put(buffer, read)
                                            if (written < read) break
                                        }
                                        if (!expanded.get() && wanted > 1 &&
                                            piece.done >= minOf(Pieces.firstSlice(total), piece.length)
                                        ) {
                                            if (expanded.compareAndSet(false, true)) {
                                                // What is left decides how many pieces it
                                                // can be, not what the whole file was worth.
                                                val count = Pieces.piecesFor(
                                                    piece.end - piece.from + 1, wanted
                                                )
                                                val cut = Pieces.cutRest(piece, count, nextIndex.getAndAdd(count))
                                                if (cut != null) {
                                                    val old = piece
                                                    piece = cut.first
                                                    active.remove(old)
                                                    active.add(piece)
                                                    all.remove(old)
                                                    all.add(piece)
                                                    cut.second.forEach {
                                                        all.add(it)
                                                        outstanding.incrementAndGet()
                                                        queue.put(it)
                                                    }
                                                    connections[job.id] = count
                                                    onlyOne.remove(job.id)
                                                    // This connection has done its
                                                    // share: the rest is queued.
                                                    break
                                                }
                                            }
                                        }
                                    }
                                }
                                } finally {
                                    // An answer that broke off before it proved
                                    // itself: held back the first time, a message
                                    // if it came again differently or as the same
                                    // short text, and the file otherwise.
                                    if (!proven && head.size() > 0) {
                                        val now = head.toByteArray()
                                        val before = brokeOff?.takeIf { it.first == headFrom }?.second
                                        when (ShortAnswer.judge(before, now)) {
                                            ShortAnswer.Verdict.FILE -> {
                                                brokeOff = null
                                                if (piece.from == headFrom) put(now, now.size)
                                            }
                                            else -> brokeOff = headFrom to now
                                        }
                                    }
                                }
                            } catch (e: ThrottledException) {
                                if (paused(job.id) || cancelled(job.id)) break
                                try {
                                    Thread.sleep(e.waitSeconds * 1000L)
                                } catch (ignored: InterruptedException) {
                                    break
                                }
                            } catch (e: StorageGuard.StorageException) {
                                // The phone, not the line: every piece stops
                                // now and keeps what it wrote.
                                storageError = e
                                rangesGone = true
                                stopAll.set(true)
                                dropConnections(job.id)
                                break
                            } catch (e: ChangedException) {
                                rangesGone = true
                                changedOnServer = true
                                stopAll.set(true)
                                dropConnections(job.id)
                                break
                            } catch (e: NoRangesException) {
                                rangesGone = true
                                noRanges = true
                                stopAll.set(true)
                                dropConnections(job.id)
                                break
                            } catch (e: RefusedException) {
                                if (paused(job.id) || cancelled(job.id)) break
                                // A refusal is not something smaller pieces
                                // fix, and asking again at once makes it worse.
                                // Wait once, keeping every offset, and ask again
                                // from where each piece stopped.
                                if (refusals.incrementAndGet() <= 1) {
                                    try {
                                        Thread.sleep(5000L)
                                    } catch (ignored: InterruptedException) {
                                        break
                                    }
                                    continue
                                }
                                stopAll.set(true)
                                dropConnections(job.id)
                                break
                            } catch (e: Exception) {
                                if (paused(job.id) || cancelled(job.id)) break
                            } finally {
                                connection?.let {
                                    untrack(job.id, it)
                                    try {
                                        it.disconnect()
                                    } catch (ignored: Exception) {
                                        // already gone
                                    }
                                }
                            }
                            if (rangesGone || piece.finished) break
                            if (piece.done > before) {
                                // It moved, so this connection was merely slow: the
                                // next request asks for the rest from here.
                                idle = 0
                                continue
                            }
                            idle++
                            // Not a byte at this offset: ask for a smaller range
                            // instead of the same one again, because a shorter
                            // connection is what gets through a throttled host.
                            if (idle >= Pieces.SPLIT_AFTER && splits.get() < Pieces.MAX_SPLITS) {
                                val cut = Pieces.split(piece, nextIndex.getAndIncrement())
                                if (cut != null) {
                                    val old = piece
                                    piece = cut.first
                                    active.remove(old)
                                    active.add(piece)
                                    all.remove(old)
                                    all.add(piece)
                                    all.add(cut.second)
                                    splits.incrementAndGet()
                                    outstanding.incrementAndGet()
                                    queue.put(cut.second)
                                    idle = 0
                                    continue
                                }
                            }
                            if (idle > Pieces.GIVE_UP_AFTER) {
                                failed = true
                                stopAll.set(true)
                                dropConnections(job.id)
                                break
                            }
                            try {
                                Thread.sleep(800L * idle)
                            } catch (ignored: InterruptedException) {
                                break
                            }
                        }
                        active.remove(piece)
                        outstanding.decrementAndGet()
                    }
                } catch (e: Throwable) {
                    CrashLog.record(this, "a download piece", e)
                } finally {
                    latch.countDown()
                }
            }.start()
        }

        // A piece that will not end - a dead mobile link can leave a socket
        // hanging past its timeouts - must not keep this worker from the next
        // file: the queue would stall behind it. The pieces are told to stop
        // and this job is left to the monitor's own account of it.
        // The wait is counted from the last byte, not from the start.
        var hung = false
        while (!latch.await(2, java.util.concurrent.TimeUnit.SECONDS)) {
            if (Pieces.hung(activity.get(), System.currentTimeMillis())) {
                hung = true
                stopAll.set(true)
                dropConnections(job.id)
                break
            }
        }
        monitor.interrupt()
        saveOffsets(job.id, null)
        try {
            file.close()
        } catch (e: Exception) {
            // already closed
        }
        db.saveParts(job.id, all.map { it.toPart() })
        if (paused(job.id) || cancelled(job.id)) return false
        storageError?.let {
            db.setJobStatus(job.id, Jobs.FAILED, StorageGuard.note(it, temp.parentFile))
            return false
        }
        if (changedOnServer) {
            // The file on the server is not the one begun: what is on the disk
            // belongs to the old one. Start again, once, from the top.
            db.saveParts(job.id, emptyList())
            Validators.clear(this, job.id)
            try {
                temp.delete()
            } catch (ignored: Throwable) {
                // Overwritten anyway.
            }
            db.setJobStatus(job.id, Jobs.RUNNING, "The file changed on the server, so Bab started it again from the beginning")
            return downloadFile(job.copy(total = 0L), temp, allowSingle, relinks)
        }
        if (noRanges) {
            // This server will not serve pieces: one connection, from the top.
            connections[job.id] = 1
            onlyOne[job.id] = JobText.OneWhy.NO_PIECES
            db.saveParts(job.id, emptyList())
            temp.delete()
            return downloadWhole(job, temp, retry = !allowSingle)
        }
        if (refused && tryPlain(job)) {
            // Another browser opens this very link: ask the way it does, from
            // the bytes already written.
            return downloadFile(job, temp, allowSingle, relinks)
        }
        if (refused && job.id in plainJobs) leavePlain(job)
        if (refused && allowSingle && (connections[job.id] ?: 1) > 1) {
            // The server may refuse many ranges at once. One stream, from the
            // top, is what a browser asks for, and it is worth one try.
            connections[job.id] = 1
            onlyOne[job.id] = JobText.OneWhy.REFUSED
            db.saveParts(job.id, emptyList())
            try {
                temp.delete()
            } catch (ignored: Throwable) {
                // A half written file is no use.
            }
            return downloadFile(job, temp, allowSingle = false)
        }
        if (refused && relinks < MAX_RELINKS) {
            // The address lives minutes, not for the whole file: ask the page for
            // a fresh one and carry on from the byte each piece stopped at.
            val fresh = freshAddress(job)
            if (fresh != null) {
                val sameFile = fresh.size <= 0 || fresh.size == total
                if (!sameFile) {
                    // A different file came back: nothing already written fits.
                    db.saveParts(job.id, emptyList())
                    try {
                        temp.delete()
                    } catch (ignored: Throwable) {
                        // A half written file is no use.
                    }
                }
                connections[job.id] = 1
                Validators.clear(this, job.id)
                return downloadFile(
                    job.copy(
                        url = fresh.url,
                        total = if (sameFile) total else fresh.size,
                        agent = fresh.agent,
                        cookie = fresh.cookie
                    ),
                    temp, allowSingle = false, relinks = relinks + 1
                )
            }
            db.setJobStatus(
                job.id, Jobs.FAILED,
                "The link was refused and the page had no fresh one to offer"
            )
            return false
        }
        if (failed) {
            db.setJobStatus(job.id, Jobs.FAILED, "The connection kept dropping")
            return false
        }
        if (done.get() <= 0L) {
            db.setJobStatus(job.id, Jobs.FAILED, "Nothing arrived, so there was nothing to save")
            return false
        }
        // The file is as long as the whole from the start, so its length
        // proves nothing: only pieces that cover every byte do. Anything short
        // is kept, offsets and all, so Retry carries on from where it stopped.
        val arrived = synchronized(all) { Pieces.allArrived(ArrayList(all), total) }
        if (!arrived) {
            db.setJobStatus(
                job.id, Jobs.FAILED,
                if (hung) "The connection went quiet before the end. Retry carries on from " +
                    Progress.percent(done.get(), total) + "%"
                else "The connection stopped before the end. Retry carries on from where it stopped"
            )
            return false
        }
        return true
    }

    private fun downloadWhole(
        job: Job,
        temp: File,
        retry: Boolean = false,
        relinks: Int = 0,
        handoff: Handoff.Live? = null
    ): Boolean {
        if (job.agent.isNullOrBlank()) return noNameToAskWith(job)
        if (handoff == null) {
            val ready = mintFirst(job)
            if (ready.url != job.url) return downloadWhole(ready, temp, retry, relinks)
        }
        relinkCount[job.id] = relinks
        var connection: HttpURLConnection? = null
        if (handoff != null && temp.exists()) temp.delete()
        // What is already on disk is kept: a link that expires mid-file must cost
        // the next request, not the whole file.
        val already = if (temp.exists()) temp.length() else 0L
        return try {
            connection = handoff?.connection ?: open(job, if (already > 0) "bytes=$already-" else null)
            track(job.id, connection)
            if (handoff == null) connection.connect()
            val wholeCode = handoff?.code ?: connection.responseCode
            if (wholeCode !in 200..299) {
                db.setJobRequest(
                    job.id, Urls.encodedRequest(job.url), wholeCode, bodyStart(connection),
                    summary(job, null, attempt(retry))
                )
                if (recoverable(wholeCode) && tryPlain(job)) {
                    // Another browser opens this very link: ask the way it does.
                    connection.disconnect()
                    return downloadWhole(job, temp, retry, relinks)
                }
                if (recoverable(wholeCode) && job.id in plainJobs) leavePlain(job)
                if (recoverable(wholeCode) && relinks < MAX_RELINKS) {
                    val fresh = freshAddress(job)
                    if (fresh != null) {
                        return downloadWhole(
                            job.copy(url = fresh.url, total = fresh.size, agent = fresh.agent, cookie = fresh.cookie),
                            temp, retry, relinks + 1
                        )
                    }
                }
                db.setJobStatus(job.id, Jobs.FAILED, "The server answered " + wholeCode)
                return false
            }
            db.setJobRequest(
                job.id, Urls.encodedRequest(job.url), wholeCode, null,
                summary(job, null, if (handoff != null) "the tap's own request, carried on" else attempt(retry))
            )
            rememberPlainWorked(job)
            if (looksLikeAPage(connection.contentType)) {
                db.setJobStatus(
                    job.id, Jobs.FAILED,
                    "The server sent a page instead of the file, so Bab did not save it"
                )
                return false
            }
            val append = already > 0 && wholeCode == 206
            if (!append) {
                // From the top: this answer is the file from now on.
                Validators.clear(this, job.id)
            }
            if (append && fileChanged(job, connection, java.util.concurrent.atomic.AtomicBoolean(true))) {
                // The rest of a different file would not fit the start on disk.
                connection.disconnect()
                Validators.clear(this, job.id)
                temp.delete()
                return downloadWhole(job, temp, retry, relinks)
            }
            if (!append) fileChanged(job, connection, java.util.concurrent.atomic.AtomicBoolean(false))
            val total = learnedTotal(connection, append, already, job.total)
            if (total > 0 && job.total != total) db.setJobProgress(job.id, if (append) already else 0L, total)
            if (total > 0) {
                val stillToCome = Space.needed(total, if (append) already else 0L)
                val free = try {
                    (temp.parentFile ?: filesDir).usableSpace
                } catch (e: Throwable) {
                    -1L
                }
                if (!Space.enough(free, stillToCome)) {
                    connection.disconnect()
                    db.setJobStatus(job.id, Jobs.FAILED, Space.note(free, stillToCome))
                    return false
                }
            }
            var written = if (append) already else 0L
            // The list and the notification are told twice a second, not on
            // every read: a write to the database and a new notification for
            // each few kilobytes cost more than the network on a fast line.
            var shownAt = System.currentTimeMillis()
            var shownBytes = written
            java.io.FileOutputStream(temp, append).use { out ->
                connection.inputStream.use { input ->
                    val buffer = ByteArray(CHUNK)
                    while (Transfer.continues(paused(job.id), cancelled(job.id), false)) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        SpeedLimit.account(read, job.id)
                        out.write(buffer, 0, read)
                        written += read
                        val now = System.currentTimeMillis()
                        if (now - shownAt >= 500) {
                            val speed = (written - shownBytes) * 1000 / (now - shownAt)
                            db.setJobProgress(job.id, written, total)
                            foreground(job.name, speedLine(written, total, speed))
                            shownAt = now
                            shownBytes = written
                        }
                    }
                }
            }
            db.setJobProgress(job.id, written, total)
            if (!paused(job.id) && !cancelled(job.id) && total > 0 && written < total) {
                // The connection ended before the end. A link that expired is
                // the usual reason: ask the page for a new one and carry on.
                if (relinks < MAX_RELINKS) {
                    val fresh = freshAddress(job)
                    if (fresh != null) {
                        return downloadWhole(
                            job.copy(url = fresh.url, total = total, agent = fresh.agent, cookie = fresh.cookie),
                            temp, retry, relinks + 1
                        )
                    }
                }
            }
            if (!paused(job.id) && !cancelled(job.id) && written <= 0) {
                // An answer that carries no bytes is not a saved file.
                db.setJobStatus(job.id, Jobs.FAILED, "The server sent no file, only an empty answer")
                return false
            }
            !paused(job.id) && !cancelled(job.id)
        } catch (e: Exception) {
            if (!paused(job.id) && !cancelled(job.id) && StorageGuard.isStorage(e, temp.parentFile)) {
                db.setJobStatus(job.id, Jobs.FAILED, StorageGuard.note(e, temp.parentFile))
                return false
            }
            if (!paused(job.id) && !cancelled(job.id) && relinks < MAX_RELINKS && temp.exists() && temp.length() > 0) {
                val fresh = freshAddress(job)
                if (fresh != null) {
                    return downloadWhole(
                        job.copy(url = fresh.url, total = job.total, agent = fresh.agent, cookie = fresh.cookie),
                        temp, retry, relinks + 1
                    )
                }
            }
            false
        } finally {
            connection?.let {
                untrack(job.id, it)
                try {
                    it.disconnect()
                } catch (ignored: Exception) {
                    // already gone
                }
            }
        }
    }

    /**
     * The size, from whatever the answer carries: Content-Range for a resumed or
     * ranged answer, Content-Length for a whole one. Zero when it does not say,
     * which is a normal state and never a reason to stop.
     */
    /**
     * Asks for one byte to learn the file's size and whether the server serves
     * pieces. The answer is thrown away; only what it said is kept.
     */
    private fun sizeFirst(job: Job): Ranges.Sized {
        var connection: HttpURLConnection? = null
        return try {
            connection = open(job, "bytes=0-0")
            track(job.id, connection, counts = false)
            connection.connect()
            val code = connection.responseCode
            Ranges.read(
                code,
                connection.getHeaderField("Content-Range"),
                connection.getHeaderField("Content-Length")?.trim()?.toLongOrNull() ?: 0L
            )
        } catch (e: Throwable) {
            Ranges.Sized(0L, false)
        } finally {
            connection?.let {
                untrack(job.id, it)
                try {
                    it.disconnect()
                } catch (ignored: Throwable) {
                    // already gone
                }
            }
        }
    }

    private fun learnedTotal(connection: HttpURLConnection, append: Boolean, already: Long, known: Long): Long {
        if (known > 0) return known
        val range = connection.getHeaderField("Content-Range")
        if (range != null) {
            val size = range.substringAfterLast('/', "").trim().toLongOrNull() ?: 0L
            if (size > 0) return size
        }
        val length = connection.getHeaderField("Content-Length")?.trim()?.toLongOrNull() ?: 0L
        if (length > 0) return if (append) already + length else length
        return 0L
    }

    /**
     * A plain account of the transfer, kept on the finished row: one stream or
     * several, and how many fresh addresses it took. That is what says whether
     * a download survived on the single connection or on a relink.
     */
    private fun howItCame(job: Job): String? {
        val relinks = relinkCount.remove(job.id) ?: 0
        // What was actually opened, not what was planned: a job that never got
        // past its first connection must not read as several, and a job that
        // used four must not read as one.
        val used = maxOf(connections[job.id] ?: 0, opened[job.id]?.get() ?: 0)
        val parts = ArrayList<String>()
        parts.add(
            when {
                used <= 1 -> "one connection"
                else -> used.toString() + " connections"
            }
        )
        if (relinks == 1) parts.add("one fresh address")
        if (relinks > 1) parts.add(relinks.toString() + " fresh addresses")
        return parts.joinToString(", ")
    }

    /**
     * The address the page hands out for this job, minted by Bab itself with the
     * job's own name, referer and cookies - not one harvested from the page's
     * traffic, which was minted for whatever client made that request. The card
     * gets a plain account of how it went either way.
     */
    private fun mintFirst(job: Job): Job {
        if (job.referer.isNullOrBlank()) return job
        if (minted.putIfAbsent(job.id, true) != null) return job
        val name = Agents.effective(job.agent)
        val result = try {
            Relink.fresh(job.referer, job.url, name, job.cookie)
        } catch (e: Throwable) {
            Relink.Minted(null, "asking the page failed: " + (e.message ?: e.javaClass.simpleName))
        }
        db.setJobMint(job.id, result.note)
        val jar = result.cookies?.takeIf { it.isNotBlank() }
        if (jar != null && jar != job.cookie) db.setJobCookie(job.id, jar)
        val fresh = result.url ?: return if (jar == null) job else job.copy(cookie = jar)
        val size = try {
            LinkSniffer.probe(fresh, name, jar ?: job.cookie).size
        } catch (e: Throwable) {
            0L
        }
        db.setJobUrl(job.id, fresh, size)
        return job.copy(url = fresh, total = size, cookie = jar ?: job.cookie)
    }

    /**
     * No guessing: an address is bound to the client that minted it, so a made up
     * name guarantees a refusal. The job says why instead.
     */
    private fun noNameToAskWith(job: Job): Boolean {
        db.setJobStatus(
            job.id, Jobs.FAILED,
            "Bab does not know the name the page was loaded with, so this link cannot be used"
        )
        return false
    }

    /** An address that has expired or been refused, rather than a file that is gone. */
    private fun recoverable(code: Int): Boolean =
        code == 401 || code == 403 || code == 404 || code == 410

    /**
     * A fresh address from the page, and the size that comes with it. Kept quiet:
     * the job stays on Downloading while this happens, because an expiring link
     * is part of a normal download on this kind of host, not an error.
     */
    private class Address(val url: String, val size: Long, val agent: String, val cookie: String?)

    private fun freshAddress(job: Job): Address? {
        // Exactly the name the page was loaded with, desktop or not: a site whose
        // player only works as a desktop client mints and serves only that
        // client, and swapping the name here is what broke the chain before.
        val current = Agents.effective(job.agent)
        val name = current
        val result = try {
            Relink.fresh(job.referer, job.url, name, job.cookie)
        } catch (e: Throwable) {
            Relink.Minted(null, "asking the page failed: " + (e.message ?: e.javaClass.simpleName))
        }
        db.setJobMint(job.id, result.note)
        val jar = result.cookies?.takeIf { it.isNotBlank() } ?: job.cookie
        val fresh = result.url
        if (fresh == null || fresh == job.url) {
            if (jar != job.cookie) db.setJobCookie(job.id, jar)
            return null
        }
        val size = try {
            LinkSniffer.probe(fresh, name, jar).size
        } catch (e: Throwable) {
            0L
        }
        if (name != current) db.setJobAgent(job.id, name)
        if (jar != job.cookie) db.setJobCookie(job.id, jar)
        db.setJobUrl(job.id, fresh, size)
        db.setJobStatus(job.id, Jobs.RUNNING, null)
        return Address(fresh, size, name, jar)
    }

    /** Which try this was, so the card says whether it was the pieces or the one stream. */
    private fun attempt(retry: Boolean): String =
        if (retry) "one connection, after the server refused the pieces" else "first try"

    // ----------------------------------------------------------------- a stream

    private fun downloadStream(job: Job, temp: File): Boolean {
        if (job.url.substringBefore('?').lowercase().endsWith(".mpd")) {
            db.setJobStatus(
                job.id, Jobs.FAILED,
                "This is a DASH stream (.mpd), and Bab only joins HLS (.m3u8) streams"
            )
            return false
        }
        val playlist = fetch(job.url)
        if (playlist == null) {
            db.setJobStatus(job.id, Jobs.FAILED, "The stream's playlist did not load")
            return false
        }
        if (playlist.trimStart().startsWith("<")) {
            db.setJobStatus(
                job.id, Jobs.FAILED,
                "This stream is DASH, not HLS, and Bab only joins HLS streams"
            )
            return false
        }
        val closed = StreamPlaylist.block(playlist)
        if (closed != null) {
            refuseEncrypted(job, closed)
            return false
        }
        var chosen = playlist
        var base = job.url
        var soundUrl: String? = null

        if (StreamPlaylist.isMaster(playlist)) {
            val master = StreamPlaylist.parseMaster(playlist)
            val (variant, audio) = StreamPlaylist.choose(master)
            if (variant == null) {
                db.setJobStatus(job.id, Jobs.FAILED, "The stream's playlist listed no picture to fetch")
                return false
            }
            soundUrl = audio?.uri?.let { resolve(job.url, it) }
            base = resolve(job.url, variant.uri)
            val inner = fetch(base)
            if (inner == null) {
                db.setJobStatus(job.id, Jobs.FAILED, "The stream's playlist for the best quality did not load")
                return false
            }
            chosen = inner
        }

        // The playlist the picture actually comes from may be closed even when
        // the master above it was not, so it is asked again here.
        val chosenClosed = StreamPlaylist.block(chosen)
        if (chosenClosed != null) {
            refuseEncrypted(job, chosenClosed)
            return false
        }
        val clip = StreamClip.get(this, job.id)
        val parts = StreamPlaylist.parts(chosen).let { all -> clip?.let { StreamClip.pick(all, it) } ?: all }
        if (parts.none { !it.init }) {
            db.setJobStatus(
                job.id, Jobs.FAILED,
                if (clip != null) "The part chosen starts after the stream ends" else "The stream's playlist listed no parts to fetch"
            )
            return false
        }

        val picture = File(temp.parentFile, temp.name + ".video")
        if (!saveSegments(job, base, parts, picture, "picture")) return false

        val sound = soundUrl?.let { url ->
            val soundPlaylist = fetch(url)
            val soundBlock = soundPlaylist?.let { StreamPlaylist.block(it) }
            val soundParts = soundPlaylist?.takeIf { soundBlock == null }
                ?.let { StreamPlaylist.parts(it) }
                ?.let { all -> clip?.let { StreamClip.pick(all, it) } ?: all } ?: emptyList()
            if (soundParts.isEmpty()) {
                // A sound track Bab cannot open is left out and said so, rather
                // than the picture he can have being thrown away with it.
                if (soundBlock != null) markSoundless(JobText.closedSound(soundBlock))
                null
            } else {
                val soundFile = File(temp.parentFile, temp.name + ".sound")
                if (saveSegments(job, url, soundParts, soundFile, "sound")) soundFile else null
            }
        }

        if (sound != null) {
            val join = Muxer.tryJoin(picture, sound, temp)
            sound.delete()
            if (join.joined) {
                picture.delete()
                joinedAudio.set(true)
                return !paused(job.id) && !cancelled(job.id)
            }
            markSoundless(join.reason)
            try {
                temp.delete()
            } catch (ignored: Throwable) {
                // A half written file is no use to anyone.
            }
            return picture.renameTo(temp) && !paused(job.id) && !cancelled(job.id)
        }

        return picture.renameTo(temp) && !paused(job.id) && !cancelled(job.id)
    }

    /** Says why an encrypted stream is left alone, naming DRM when it is DRM. */
    private fun refuseEncrypted(job: Job, block: StreamPlaylist.Block) {
        db.setJobStatus(job.id, Jobs.FAILED, JobText.closedStream(block))
    }

    /**
     * The 16 bytes a playlist names as its key, asked for with the job's own
     * identity and cookies: a key is served to the same player the parts are.
     * Fetched once per address and kept for the job, because a playlist can
     * change key and every part under one key would otherwise ask again.
     */
    private fun keyBytes(job: Job, url: String, cache: MutableMap<String, ByteArray>): ByteArray? {
        cache[url]?.let { return it }
        var connection: HttpURLConnection? = null
        val bytes = try {
            connection = open(job, null, url)
            connection.connect()
            if (connection.responseCode !in 200..299) {
                null
            } else {
                connection.inputStream.use { input ->
                    // One byte over the size of a key: more than sixteen is not
                    // a plain key, and reading the seventeenth says so cheaply.
                    val buffer = ByteArray(HlsAes.KEY_BYTES + 1)
                    var read = 0
                    while (read < buffer.size) {
                        val step = input.read(buffer, read, buffer.size - read)
                        if (step <= 0) break
                        read += step
                    }
                    if (read == HlsAes.KEY_BYTES) buffer.copyOf(read) else null
                }
            }
        } catch (e: Exception) {
            null
        } finally {
            connection?.let {
                try {
                    it.disconnect()
                } catch (ignored: Exception) {
                    // already gone
                }
            }
        }
        if (bytes != null) cache[url] = bytes
        return bytes
    }

    /** How a key is named to him: its own last piece of address, not a URL. */
    private fun keyName(url: String): String {
        val last = url.substringBefore('?').substringAfterLast('/')
        return if (last.isEmpty()) Urls.host(url) else last
    }

    /** Downloads one playlist's parts into a single file. */
    private fun saveSegments(
        job: Job,
        startBase: String,
        parts: List<StreamPlaylist.Part>,
        target: File,
        label: String
    ): Boolean {
        var base = startBase
        var relinks = 0
        // The keys this playlist uses, asked for once each. A playlist that
        // changes key carries several, and each part is opened with its own.
        val keys = HashMap<String, ByteArray>()
        target.outputStream().use { out ->
            for ((index, part) in parts.withIndex()) {
                if (paused(job.id) || cancelled(job.id)) return false
                var attempt = 0
                var done = false
                while (!done) {
                    if (paused(job.id) || cancelled(job.id)) return false
                    var connection: HttpURLConnection? = null
                    try {
                        // The key is asked for before the part, so a stream whose
                        // key will not come says so by name instead of failing at
                        // the end with the bytes of an unopened part on disk.
                        val key = part.key
                        val keyUrl = key?.let { resolve(base, it.uri) }
                        val keyLabel = keyUrl?.let { keyName(it) } ?: ""
                        val secret = keyUrl?.let { keyBytes(job, it, keys) }
                        if (keyUrl != null && secret == null) {
                            db.setJobStatus(
                                job.id, Jobs.FAILED,
                                "The stream's key did not load: " + keyLabel
                            )
                            return false
                        }
                        connection = open(job, null, resolve(base, part.uri))
                        track(job.id, connection)
                        connection.connect()
                        val code = connection.responseCode
                        if (code in 200..299) {
                            if (secret == null) {
                                connection.inputStream.use { input ->
                                    val buffer = ByteArray(CHUNK)
                                    while (Transfer.continues(paused(job.id), cancelled(job.id), false)) {
                                        val read = input.read(buffer)
                                        if (read <= 0) break
                                        SpeedLimit.account(read, job.id)
                                        out.write(buffer, 0, read)
                                    }
                                }
                            } else {
                                // A part's padding sits at its end, so an encrypted
                                // part is read whole before it is opened; only the
                                // parts that carry a key take this path.
                                val sealed = ByteArrayOutputStream()
                                connection.inputStream.use { input ->
                                    val buffer = ByteArray(CHUNK)
                                    while (Transfer.continues(paused(job.id), cancelled(job.id), false)) {
                                        val read = input.read(buffer)
                                        if (read <= 0) break
                                        SpeedLimit.account(read, job.id)
                                        sealed.write(buffer, 0, read)
                                    }
                                }
                                if (paused(job.id) || cancelled(job.id)) return false
                                val iv = key?.iv ?: HlsAes.ivFor(part.sequence)
                                val plain = if (part.init) {
                                    // The decoder setup is opened when the key turns
                                    // it into an MP4 box and kept as it came when it
                                    // does not: some packagers leave it clear.
                                    HlsAes.initBytes(sealed.toByteArray(), secret, iv)
                                } else {
                                    HlsAes.decrypt(sealed.toByteArray(), secret, iv)
                                }
                                if (plain == null) {
                                    db.setJobStatus(
                                        job.id, Jobs.FAILED,
                                        "The stream's key would not open part " + (index + 1) +
                                            " of " + parts.size + ": " + keyLabel
                                    )
                                    return false
                                }
                                out.write(plain)
                            }
                            done = true
                        } else if (recoverable(code) && relinks < MAX_RELINKS) {
                            // The address that serves the parts has expired. Mint
                            // a new one and carry on from this part, keeping what
                            // is already written.
                            val fresh = freshAddress(job)
                            if (fresh == null) {
                                db.setJobStatus(
                                    job.id, Jobs.FAILED,
                                    "The stream's address was refused at part " + (index + 1) +
                                        " of " + parts.size + ", and the page had no fresh one"
                                )
                                return false
                            }
                            base = fresh.url
                            relinks++
                            relinkCount[job.id] = relinks
                        } else {
                            db.setJobStatus(
                                job.id, Jobs.FAILED,
                                "The server answered " + code + " at part " + (index + 1) +
                                    " of " + parts.size
                            )
                            return false
                        }
                    } catch (e: Exception) {
                        if (paused(job.id) || cancelled(job.id)) return false
                        if (StorageGuard.isStorage(e, target.parentFile)) {
                            db.setJobStatus(job.id, Jobs.FAILED, StorageGuard.note(e, target.parentFile))
                            return false
                        }
                        attempt++
                        if (attempt > 3) {
                            db.setJobStatus(
                                job.id, Jobs.FAILED,
                                "The connection kept dropping at part " + (index + 1) +
                                    " of " + parts.size
                            )
                            return false
                        }
                        try {
                            Thread.sleep(700L * attempt)
                        } catch (ignored: InterruptedException) {
                            return false
                        }
                    } finally {
                        connection?.let {
                            untrack(job.id, it)
                            try {
                                it.disconnect()
                            } catch (ignored: Exception) {
                                // already gone
                            }
                        }
                    }
                }
                db.setJobProgress(job.id, (index + 1).toLong(), parts.size.toLong())
                foreground(job.name, label + "  ·  " + (index + 1) + " of " + parts.size)
            }
        }
        return !paused(job.id) && !cancelled(job.id)
    }

    private fun resolve(base: String, relative: String): String {
        if (relative.startsWith("http://") || relative.startsWith("https://")) return relative
        val root = base.substringBefore('?').substringBeforeLast('/')
        return if (relative.startsWith("/")) {
            val scheme = base.substringBefore("://")
            val host = base.substringAfter("://").substringBefore('/')
            "$scheme://$host$relative"
        } else {
            "$root/$relative"
        }
    }

    private fun fetch(url: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = Net.open(url).apply {
                connectTimeout = 15000
                readTimeout = 20000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", Agents.effective(null))
            }
            connection.connect()
            if (connection.responseCode !in 200..299) null else connection.inputStream.bufferedReader().readText()
        } catch (e: Exception) {
            null
        } finally {
            try {
                connection?.disconnect()
            } catch (ignored: Exception) {
                // already gone
            }
        }
    }

    // ------------------------------------------------------------- the finish

    /**
     * A finished file goes to the phone's own Downloads folder, under Bab, where
     * every other app can see it. If that cannot be done the file stays in the
     * app's folder and the row says so, rather than pretending it was saved
     * somewhere he can find.
     */
    private fun publish(job: Job, temp: File): String? {
        val mime = job.mime ?: LinkSniffer.mimeFor(job.url)
        val published = PublicStorage.save(this, temp, job.name, mime, job.url, job.category)
        if (published != null) return published
        return temp.absolutePath
    }

    // ------------------------------------------------------------- the chrome

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW)
        channel.description = "Files Bab is downloading"
        manager.createNotificationChannel(channel)
        // The ending is worth a sound; the progress is not.
        val done = NotificationChannel(DONE_CHANNEL, "Finished downloads", NotificationManager.IMPORTANCE_DEFAULT)
        done.description = "A download that finished or failed, waiting for you"
        done.enableVibration(true)
        manager.createNotificationChannel(done)
    }

    /** Puts a notification in front, with the typed form where the phone takes it. */
    private fun startForegroundNow(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "starting the download notification", e)
            try {
                startForeground(NOTIFICATION_ID, notification)
            } catch (second: Throwable) {
                CrashLog.record(this, "starting the download notification, second try", second)
                try {
                    stopForegroundCompat()
                } catch (ignored: Throwable) {
                    // Already down.
                }
                stopSelf()
            }
        }
    }

    private fun foreground(title: String, text: String, jobId: Long = -1L, paused: Boolean = false) {
        // A paused or cancelled job must not put its progress row back after the
        // pause has already replaced it.
        if (jobId > 0 && (this.paused(jobId) || cancelled(jobId))) return
        val notification = build(title, text, 0, 0, true, jobId, paused)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Throwable) {
            // Some phones refuse the typed form. The plain one is enough to
            // keep the download alive, and the reason is kept for Settings.
            CrashLog.record(this, "starting the download notification", e)
            try {
                startForeground(NOTIFICATION_ID, notification)
            } catch (second: Throwable) {
                // Android kills any service that asked to be foreground and
                // never got there, so it is stopped here first, on purpose.
                CrashLog.record(this, "starting the download notification, second try", second)
                try {
                    stopForegroundCompat()
                } catch (ignored: Throwable) {
                    // Already down.
                }
                stopSelf()
            }
        }
    }

    private fun build(
        title: String,
        text: String,
        done: Long,
        total: Long,
        ongoing: Boolean,
        jobId: Long = -1L,
        paused: Boolean = false
    ): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, DownloadsActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setContentIntent(open)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (jobId > 0) {
            if (paused) {
                builder.addAction(0, "Resume", command(ACTION_RESUME, jobId))
            } else {
                builder.addAction(0, "Pause", command(ACTION_PAUSE, jobId))
            }
            builder.addAction(0, "Cancel", command(ACTION_CANCEL, jobId))
        }
        builder.addAction(0, "Stop all", command(ACTION_PAUSE_ALL, -1L))
        val percent = Progress.percent(done, total)
        if (percent >= 0) {
            builder.setProgress(100, percent, false)
            builder.setSubText(percent.toString() + "%")
        } else {
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    /**
     * The ending: a finished or failed download stays in the shade until he
     * removes it, with a sound once, and several endings are grouped rather than
     * filling the shade one by one.
     */
    private fun notifyFinished(job: Job) {
        val failed = job.status == Jobs.FAILED
        val text = if (failed) {
            job.error?.takeIf { it.isNotBlank() } ?: "The download did not finish"
        } else {
            "Saved to " + PublicStorage.whereFor(job.name, job.mime, job.url, job.category)
        }
        val notification = NotificationCompat.Builder(this, DONE_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle((if (failed) "Download failed: " else "Download finished: ") + job.name)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setGroup(GROUP_DONE)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, job.id.toInt(), Intent(this, DownloadsActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()
        // One notification for all of it: the ending is a line in it, not a
        // second row in the shade.
        refreshShade()
    }

    /** One line for a batch, so ten files finishing do not post ten rows. */
    private fun groupEndings(manager: NotificationManager) {
        try {
            val recent = db.jobs().filter { it.status == Jobs.DONE || it.status == Jobs.FAILED }
                .take(6)
            if (recent.size < 2) return
            val text = recent.size.toString() + " downloads ended"
            val summary = NotificationCompat.Builder(this, DONE_CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_download)
                .setContentTitle("Bab")
                .setContentText(text)
                .setGroup(GROUP_DONE)
                .setGroupSummary(true)
                .setAutoCancel(true)
                .setContentIntent(
                    PendingIntent.getActivity(
                        this, 1, Intent(this, DownloadsActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
                .build()
            manager.notify(GROUP_SUMMARY, summary)
        } catch (e: Throwable) {
            CrashLog.record(this, "grouping finished downloads", e)
        }
    }

    /**
     * What is left in the shade when a download is paused from there: the same
     * row with Resume on it, and nothing deleted.
     */
    private fun pausedNote(job: Job?, all: Boolean) {
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val open = PendingIntent.getActivity(
                this, 0, Intent(this, DownloadsActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_download)
                .setContentTitle(if (all) "Downloads paused" else (job?.name ?: "Paused"))
                .setContentText("Paused. Resume when you are ready")
                .setOngoing(false)
                .setOnlyAlertOnce(true)
                .setAutoCancel(false)
                .setContentIntent(open)
                .setPriority(NotificationCompat.PRIORITY_LOW)
            if (all) {
                builder.addAction(0, "Resume all", command(ACTION_RESUME_ALL, -1L))
            } else if (job != null) {
                builder.addAction(0, "Resume", command(ACTION_RESUME, job.id))
                builder.addAction(0, "Cancel", command(ACTION_CANCEL, job.id))
            }
            manager.notify(NOTIFICATION_ID + 1, builder.build())
        } catch (e: Throwable) {
            CrashLog.record(this, "showing a paused download", e)
        }
    }

    /**
     * The single download notification: one line per job, three actions, updated
     * in place. While anything is moving it is the ongoing one; when everything
     * has ended it stays as a normal notification until he clears it, because a
     * finished or failed download waits for him.
     */
    private fun refreshShade() {
        try {
            val jobs = db.jobs()
            if (jobs.isEmpty()) {
                clearProgress()
                return
            }
            val (lines, more) = ShadeLines.lines(jobs)
            val open = PendingIntent.getActivity(
                this, 0, Intent(this, DownloadsActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val moving = jobs.any { it.status == Jobs.RUNNING }
            val builder = NotificationCompat.Builder(this, if (moving) CHANNEL else DONE_CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_download)
                .setContentTitle(ShadeLines.title(jobs))
                .setContentIntent(open)
                .setOnlyAlertOnce(true)
                .setAutoCancel(!moving)
                .setOngoing(moving)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(0, "Start all", command(ACTION_RESUME_ALL, -1L))
                .addAction(0, "Stop all", command(ACTION_PAUSE_ALL, -1L))
                .addAction(0, "Exit", command(ACTION_HIDE, -1L))
            val style = NotificationCompat.InboxStyle()
            lines.forEach { line ->
                style.addLine(line.name + "    " + line.right)
            }
            if (more > 0) style.addLine("and " + more + " more")
            style.setSummaryText(if (moving) "Bab is downloading" else "Bab")
            builder.setStyle(style)
            val overall = ShadeLines.overall(jobs)
            if (overall >= 0 && moving) {
                builder.setProgress(100, overall, false)
                builder.setSubText(overall.toString() + "%")
            } else {
                builder.setProgress(0, 0, false)
            }
            val notification = builder.build()
            if (moving) {
                startForegroundNow(notification)
            } else {
                stopForegroundCompat()
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.notify(NOTIFICATION_ID, notification)
            }
        } catch (e: Throwable) {
            CrashLog.record(this, "showing the download notification", e)
        }
    }

    /** The progress row goes: no speed, no estimate, nothing to misread. */
    private fun clearProgress() {
        try {
            stopForegroundCompat()
        } catch (e: Throwable) {
            // Nothing in front.
        }
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(NOTIFICATION_ID)
            manager.cancel(NOTIFICATION_ID + 2)
        } catch (e: Throwable) {
            // Nothing left to clear.
        }
    }

    /** And the paused row goes when the work starts again. */
    private fun clearPaused() {
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(NOTIFICATION_ID + 1)
        } catch (e: Throwable) {
            // Nothing left to clear.
        }
    }

    /** A notification button, delivered back to this service. */
    private fun command(action: String, id: Long): PendingIntent = PendingIntent.getService(
        this,
        (action + id).hashCode(),
        Intent(this, DownloadService::class.java).setAction(action).putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun startMonitor(
        job: Job,
        done: AtomicLong,
        total: Long,
        activity: AtomicLong,
        pieces: () -> List<ShadeCard.Bit>
    ): Thread {
        val monitor = Thread {
            var lastBytes = done.get()
            var lastTime = System.currentTimeMillis()
            var lastSeen = lastBytes
            var stillSince = lastTime
            try {
                while (!Thread.currentThread().isInterrupted) {
                    Thread.sleep(1000)
                    val now = done.get()
                    val time = System.currentTimeMillis()
                    val speed = ((now - lastBytes) * 1000.0 / (time - lastTime).coerceAtLeast(1)).toLong()
                    lastBytes = now
                    lastTime = time
                    db.setJobProgress(job.id, now, total)
                    try {
                        saveOffsetsNow(job.id)
                    } catch (e: Throwable) {
                        // The offsets are saved again a second later.
                    }
                    if (!cardForeground(job, now, total, speed, pieces)) {
                        foreground(job.name, speedLine(now, total, speed))
                    }
                    summaryIfBusy()
                    // Slow is not dead. This host gives about 100 KB/s per
                    // connection and drops the ones that stall, so the only thing
                    // worth stopping is a job where no piece anywhere has
                    // delivered a byte for two minutes.
                    val moved = activity.get()
                    val open = live[job.id]?.isNotEmpty() == true
                    if (moved != lastSeen || open) {
                        // A connection that is still open is not a dead one: it
                        // has its own read timeout, and it will fail by itself if
                        // the other end has gone. Only a job with nothing open
                        // and nothing arriving is worth stopping.
                        lastSeen = moved
                        stillSince = time
                    } else if (time - stillSince > Pieces.SILENCE_MS) {
                        db.setJobStatus(
                            job.id, Jobs.FAILED,
                            "Nothing arrived for " + (Pieces.SILENCE_MS / 60000) +
                                " minutes, so Bab stopped it. What it had is kept."
                        )
                        stalledJobs.add(job.id)
                        cancelledJobs.add(job.id)
                        dropConnections(job.id)
                        break
                    }
                }
            } catch (e: InterruptedException) {
                // finished
            } catch (e: Throwable) {
                CrashLog.record(this, "the download monitor", e)
            }
        }
        monitor.start()
        return monitor
    }

    /**
     * The download as a card in the shade: a ring with the percent, the name,
     * the size, speed and time left as three small cards, and a bar for each
     * connection, with Pause, Cancel and Stop all under it. False when it
     * could not be made, and the plain row is shown instead.
     */
    private fun cardForeground(
        job: Job,
        done: Long,
        total: Long,
        speed: Long,
        pieces: () -> List<ShadeCard.Bit>
    ): Boolean {
        if (paused(job.id) || cancelled(job.id)) return true
        return try {
            val permille = ShadeCard.permille(done, total)
            val percent = if (total > 0) (permille / 10).toString() + "%" else "…"
            val big = android.widget.RemoteViews(packageName, R.layout.notif_download)
            big.setProgressBar(R.id.ring, 1000, permille, false)
            big.setTextViewText(R.id.percent, percent)
            big.setTextViewText(R.id.name, job.name)
            big.setTextViewText(R.id.size, ShadeCard.size(done, total))
            big.setTextViewText(R.id.speed, ShadeCard.speed(speed))
            val left = ShadeCard.left(done, total, speed)
            if (left != null) {
                big.setTextViewText(R.id.left, left)
                big.setViewVisibility(R.id.left, android.view.View.VISIBLE)
            } else {
                big.setViewVisibility(R.id.left, android.view.View.GONE)
            }
            big.removeAllViews(R.id.segments)
            val bars = ShadeCard.bars(pieces())
            bars.forEach { share ->
                val bar = android.widget.RemoteViews(packageName, R.layout.notif_segment)
                bar.setProgressBar(R.id.seg, 1000, share, false)
                if (Build.VERSION.SDK_INT >= 31) {
                    bar.setColorStateList(
                        R.id.seg, "setProgressTintList",
                        android.content.res.ColorStateList.valueOf(Beams.color(job.id))
                    )
                }
                big.addView(R.id.segments, bar)
            }
            big.setViewVisibility(R.id.segments, if (bars.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE)

            val small = android.widget.RemoteViews(packageName, R.layout.notif_download_small)
            small.setProgressBar(R.id.ring, 1000, permille, false)
            small.setTextViewText(R.id.percent, if (total > 0) (permille / 10).toString() else "…")
            small.setTextViewText(R.id.name, job.name)
            small.setTextViewText(R.id.line, speedLine(done, total, speed))
            // The download's own colour, as in the list and beside the prism.
            if (Build.VERSION.SDK_INT >= 31) {
                val tint = android.content.res.ColorStateList.valueOf(Beams.color(job.id))
                big.setColorStateList(R.id.ring, "setProgressTintList", tint)
                small.setColorStateList(R.id.ring, "setProgressTintList", tint)
            }

            val open = PendingIntent.getActivity(
                this, 0, Intent(this, DownloadsActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_download)
                .setContentTitle(job.name)
                .setContentText(speedLine(done, total, speed))
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(small)
                .setCustomBigContentView(big)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setAutoCancel(false)
                .setContentIntent(open)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(0, "Pause", command(ACTION_PAUSE, job.id))
                .addAction(0, "Cancel", command(ACTION_CANCEL, job.id))
                .addAction(0, "Stop all", command(ACTION_PAUSE_ALL, -1L))
                .build()
            if (paused(job.id) || cancelled(job.id)) return true
            startForegroundNow(notification)
            true
        } catch (e: Throwable) {
            CrashLog.record(this, "showing the download card", e)
            false
        }
    }

    /** One line for the whole queue when several downloads are going at once. */
    private fun summaryIfBusy() {
        try {
            val running = db.jobs().filter { it.status == Jobs.RUNNING }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (running.size < 2) {
                // One download left, or none: its own notification says enough.
                manager.cancel(NOTIFICATION_ID + 2)
                return
            }
            val total = running.sumOf { it.total.coerceAtLeast(0) }
            val done = running.sumOf { it.done }
            val text = running.size.toString() + " downloads" +
                if (total > 0) "   ·   " + (done * 100 / total) + "%" else ""
            val notification = build("Bab is downloading", text, 0, 0, true)
            manager.notify(NOTIFICATION_ID + 2, notification)
        } catch (e: Throwable) {
            CrashLog.record(this, "showing the download summary", e)
        }
    }

    private fun speedLine(done: Long, total: Long, speed: Long): String {
        val parts = ArrayList<String>()
        if (total > 0) parts.add("${(done * 100 / total)}%")
        if (speed > 0) parts.add("${bytes(speed)}/s")
        if (total > done && speed > 0) {
            val left = (total - done) / speed
            parts.add(leftText(left))
        }
        if (parts.isEmpty()) parts.add(bytes(done))
        return parts.joinToString("   ·   ")
    }

    private fun leftText(seconds: Long): String {
        return if (seconds < 60) "${seconds}s left" else "${seconds / 60}m ${seconds % 60}s left"
    }

    private fun bytes(value: Long): String {
        val kb = value / 1024.0
        return if (kb < 1024) String.format(java.util.Locale.US, "%.0f KB", kb)
        else String.format(java.util.Locale.US, "%.1f MB", kb / 1024.0)
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    /**
     * A connection that looks like it came from the page: the same agent, the
     * page as the referer, and the site's cookies. A hotlink-protected server
     * answers 403 without them, which is what "the server did not send the file"
     * was hiding.
     */
    private fun open(job: Job, range: String? = null, target: String = job.url): HttpURLConnection {
        val connection = Net.open(Urls.encodedRequest(target)).apply {
            connectTimeout = 15000
            readTimeout = 20000
            instanceFollowRedirects = true
        }
        if (range != null) connection.setRequestProperty("Range", range)
        val (agent, referer, cookie) = asked(job)
        // Always a browser's name: a host that serves browsers and refuses
        // anything else reads this string, and no name at all is refused too.
        connection.setRequestProperty("User-Agent", agent)
        // Only the page he actually came from. A made-up referer is worse than
        // none: this CDN refuses a foreign one where another host did not care,
        // and a plain request with no referer is what answered 200 elsewhere.
        referer?.let { connection.setRequestProperty("Referer", it) }
        cookie?.let { connection.setRequestProperty("Cookie", it) }
        // A site login he saved for this server (https only, that site only),
        // Basic or Digest, whichever the server asks for.
        SiteLogins.authorization(this, target, agent)?.let { connection.setRequestProperty("Authorization", it) }
        connection.setRequestProperty("Accept", "*/*")
        // The bytes as the server keeps them, asked the way Chrome asks for
        // media: some servers refuse a bare "identity" (Prism #575).
        connection.setRequestProperty("Accept-Encoding", ShortAnswer.ENCODING)
        return connection
    }

    /**
     * Jobs asking the way another browser does when the link is pasted into
     * it: Chrome's own name, no page, no cookies. A server that refuses the
     * page's WebView but serves that link to any browser gets this second try.
     */
    private val plainJobs = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()
    private val plainTried = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()

    /** The name, referer and cookie a request for this job goes out with. */
    private fun asked(job: Job): Triple<String, String?, String?> {
        val agent = Agents.effective(job.agent)
        if (job.id in plainJobs) return Triple(UserAgents.plainBrowser(agent), null, null)
        return Triple(
            agent,
            job.referer?.takeIf { it.isNotBlank() },
            job.cookie?.takeIf { it.isNotBlank() }
        )
    }

    private fun summary(job: Job, range: String?, attempt: String? = null): String {
        val (agent, referer, cookie) = asked(job)
        val how = listOfNotNull(
            attempt,
            if (job.id in plainJobs) "as a plain browser, the way a pasted link is opened" else null,
            Net.label()
        ).joinToString(" · ")
        return RequestSummary.of(referer, agent, cookie, range, how)
    }

    /**
     * After a refusal, whether to try once more as a plain browser. True the
     * first time for a job; the host is then remembered if that works.
     */
    private fun tryPlain(job: Job): Boolean {
        if (job.id in plainJobs || !plainTried.add(job.id)) return false
        plainJobs.add(job.id)
        return true
    }

    /** A plain request was refused too: go back to the page's own way for the relink. */
    private fun leavePlain(job: Job) {
        plainJobs.remove(job.id)
        Prefs.setPlainHost(Urls.host(job.url), false)
    }

    /** A host that served the plain request is asked that way from the start next time. */
    private fun startPlainIfKnown(job: Job) {
        if (Prefs.plainHost(Urls.host(job.url))) {
            plainJobs.add(job.id)
            plainTried.add(job.id)
        }
    }

    private fun rememberPlainWorked(job: Job) {
        if (job.id in plainJobs) Prefs.setPlainHost(Urls.host(job.url), true)
    }

    /** The scheme and host of an address, with the trailing slash. */
    private fun originOf(url: String): String? {
        return try {
            val uri = java.net.URI(url)
            val scheme = uri.scheme ?: return null
            val host = uri.host ?: return null
            scheme + "://" + host + "/"
        } catch (e: Throwable) {
            null
        }
    }

    /** The first lines of an error body: servers say why there. */
    private fun bodyStart(connection: HttpURLConnection): String? {
        return try {
            val stream = connection.errorStream ?: return null
            val text = stream.bufferedReader().use { it.readText() }
            text.replace(Regex("\\s+"), " ").trim().take(400).ifEmpty { null }
        } catch (e: Throwable) {
            null
        }
    }

    /** A page where the file should be: not the file, and worth saying so. */
    private fun looksLikeAPage(type: String?): Boolean {
        val said = (type ?: "").lowercase()
        return said.startsWith("text/html") || said.startsWith("application/xhtml") ||
            said.startsWith("application/json")
    }

    /** Remembers a connection under the job that opened it. */
    private fun track(id: Long, connection: HttpURLConnection, counts: Boolean = true) {
        val list = live.computeIfAbsent(id) { java.util.Collections.synchronizedList(ArrayList()) }
        list.add(connection)
        // Every connection that carries a piece of the file is counted, so the
        // finished row can say how many it really took. A one-byte probe asks
        // the server a question and carries nothing, so it is not one.
        if (counts) opened.computeIfAbsent(id) { AtomicInteger() }.incrementAndGet()
    }

    private fun untrack(id: Long, connection: HttpURLConnection) {
        live[id]?.remove(connection)
    }

    /**
     * Cuts the connections of one job, or of every job when the id is -1. Pausing
     * one download must not stop the others.
     */
    private fun dropConnections(jobId: Long) {
        val targets = if (jobId < 0) {
            live.values.toList()
        } else {
            listOfNotNull(live[jobId])
        }
        targets.forEach { list ->
            synchronized(list) {
                list.forEach {
                    try {
                        it.disconnect()
                    } catch (ignored: Exception) {
                        // already gone
                    }
                }
                list.clear()
            }
        }
    }
}
