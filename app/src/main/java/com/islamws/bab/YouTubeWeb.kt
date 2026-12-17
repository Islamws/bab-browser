package com.islamws.bab

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * Reads a video's sound out of the page Bab itself loads.
 *
 * YouTube gives a plain request a player answer with no address for the sound.
 * The address appears only for a page that has run the challenge program the
 * page ships, and that program answers only on YouTube's own page: it is loaded
 * there through a policy the page allows, it is run there, and the proof it
 * produces is exchanged for a token. All of that happens inside this hidden
 * page, and what comes back to the app is the sound's address and its name.
 *
 * The view is never seen. It is attached to the window for the length of one
 * read - a detached WebView does not reliably run scripts - and thrown away
 * afterwards.
 */
object YouTubeWeb {

    /** How long one read may take before it is called off. The page's own work is the slow part. */
    private const val LIMIT = 60000L

    /** How often the page is asked whether it has an answer yet. */
    private const val STEP = 400L

    /** What one read found: the sound, or the step it stopped at and why. */
    class Look(val sound: YouTube.Sound?, val step: String, val problem: String?, val page: String)

    /**
     * Reads the sound of this video. The answer arrives on the main thread, and
     * a look with no sound always carries the step and the reason.
     */
    fun read(activity: Activity, videoId: String, onDone: (Look) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        var finished = false
        var view: WebView? = null
        var started = 0L

        fun finish(look: Look) {
            if (finished) return
            finished = true
            main.removeCallbacksAndMessages(null)
            try {
                (view?.parent as? ViewGroup)?.removeView(view)
                view?.stopLoading()
                view?.destroy()
            } catch (e: Throwable) {
                // It is going anyway.
            }
            view = null
            onDone(look)
        }

        /** Asks the page what it has so far, and looks again until it answers or time runs out. */
        fun poll(target: WebView) {
            if (finished) return
            if (System.currentTimeMillis() - started > LIMIT) {
                finish(Look(null, "waiting", "the page did not finish in time", ""))
                return
            }
            target.evaluateJavascript(ASK) { raw ->
                if (finished) return@evaluateJavascript
                val text = MiniJson.text(MiniJson.parse(raw ?: ""))
                val state = text?.let { MiniJson.parse(it) } as? Map<*, *>
                val step = MiniJson.text(state?.get("step")).orEmpty()
                val page = MiniJson.text(state?.get("page")).orEmpty()
                if (MiniJson.text(state?.get("state")) == "done") {
                    val problem = MiniJson.text(state?.get("problem"))
                    val sound = (state?.get("sound") as? Map<*, *>)?.let { found ->
                        val url = MiniJson.text(found["url"])
                        if (url.isNullOrBlank()) null else YouTube.Sound(
                            url,
                            MiniJson.text(found["mime"]) ?: "audio/mp4",
                            MiniJson.number(found["size"])?.toLong() ?: 0L,
                            MiniJson.text(found["title"]).orEmpty(),
                            MiniJson.text(found["author"]).orEmpty(),
                            MiniJson.number(found["seconds"])?.toInt() ?: 0
                        )
                    }
                    finish(Look(sound, step, problem, page))
                    return@evaluateJavascript
                }
                main.postDelayed({ poll(target) }, STEP)
            }
        }

        main.post {
            try {
                val web = WebView(activity)
                view = web
                @SuppressLint("SetJavaScriptEnabled")
                val settings = web.settings
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = YouTube.DESKTOP
                settings.mediaPlaybackRequiresUserGesture = true
                settings.setSupportMultipleWindows(false)
                settings.blockNetworkImage = true
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

                web.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(target: WebView?, address: String?) {
                        if (finished) return
                        started = System.currentTimeMillis()
                        target?.evaluateJavascript(SCRIPT.replace("__VID__", videoId)) { }
                        main.postDelayed({ if (target != null) poll(target) }, STEP)
                    }

                    override fun onReceivedError(
                        target: WebView?,
                        request: android.webkit.WebResourceRequest?,
                        error: android.webkit.WebResourceError?
                    ) {
                        if (request?.isForMainFrame == true) {
                            finish(Look(null, "page", "the page would not load", ""))
                        }
                    }
                }

                val host = activity.findViewById<ViewGroup>(android.R.id.content)
                    ?: (activity.window?.decorView as? ViewGroup)
                if (host == null) {
                    finish(Look(null, "page", "there was nowhere to put the page", ""))
                    return@post
                }
                web.alpha = 0f
                web.visibility = View.INVISIBLE
                host.addView(web, ViewGroup.LayoutParams(1, 1))
                main.postDelayed({ finish(Look(null, "page", "the page took too long to load", "")) }, LIMIT)
                web.loadUrl(YouTube.HOME)
            } catch (e: Throwable) {
                CrashLog.record(activity, "reading a YouTube video in the browser", e)
                finish(Look(null, "page", e.message ?: e.javaClass.simpleName, ""))
            }
        }
    }

    /** What the page has so far, as JSON, so the app can wait without guessing. */
    private const val ASK = "(function(){try{return JSON.stringify(window.__babYt||{state:'none',step:'page'});}" +
        "catch(e){return JSON.stringify({state:'done',step:'page',problem:'the page could not be read'});}})()"

    /**
     * The whole read, run inside YouTube's own page.
     *
     * In order: the page's challenge program is taken from a fresh copy of the
     * page, loaded through a policy the page allows, and run; the proof it
     * returns is exchanged for a twelve-hour integrity token; a proof for this
     * video is minted from that token without another round trip; and the player
     * is asked for the video as the client that answers with plain addresses.
     *
     * Every step writes itself down, so a read that stops says where it stopped.
     */
    private val SCRIPT = """
(function(){
  if (window.__babYt) return "started";
  var out = window.__babYt = {state:"running", step:"page", page:(document.title||"").slice(0,120)};
  var vid = "__VID__";
  function stop(step, e){
    out.state = "done";
    out.step = step;
    out.problem = String((e && (e.message || e)) || "failed").slice(0, 220);
  }
  (async function(){
    try {
      var html = await (await fetch("https://www.youtube.com/", {credentials:"include"})).text();
      var at = html.indexOf("ytAtN({'R':");
      if (at < 0) throw new Error("the page carried no challenge");
      var open = html.indexOf("'", at + 12);
      var close = -1;
      for (var i = open + 1; i < html.length; i++) {
        if (html.charAt(i) === "'" && html.charAt(i - 1) !== "\\") { close = i; break; }
      }
      if (open < 0 || close < 0) throw new Error("the challenge was not closed");
      var body = html.slice(open + 1, close)
        .replace(/\\x([0-9a-fA-F]{2})/g, function(_, h){ return String.fromCharCode(parseInt(h, 16)); });
      var data = JSON.parse(body);
      var bg = data.bgChallenge || (data.R && data.R.bgChallenge);
      if (!bg || !bg.program) throw new Error("the challenge carried no program");
      out.step = "challenge";
      var cfg = (window.ytcfg && ytcfg.get) ? ytcfg : null;
      var event = cfg ? cfg.get("EVENT_ID") : null;
      var visitor = cfg ? cfg.get("VISITOR_DATA") : null;
      window.yt = {config_: {EVENT_ID: event}};
      var source = bg.interpreterUrl.privateDoNotAccessOrElseTrustedResourceUrlWrappedValue;
      if (source.indexOf("//") === 0) source = "https:" + source;
      var policy = null;
      try {
        policy = window.trustedTypes
          ? trustedTypes.createPolicy("bab" + Math.floor(Math.random() * 1000000), {createScriptURL: function(u){ return u; }})
          : null;
      } catch (e) { policy = null; }
      await new Promise(function(res, rej){
        var el = document.createElement("script");
        el.src = policy ? policy.createScriptURL(source) : source;
        el.onload = function(){ res(1); };
        el.onerror = function(){ rej(new Error("the challenge program would not load")); };
        document.head.appendChild(el);
        setTimeout(function(){ rej(new Error("the challenge program took too long to load")); }, 15000);
      });
      out.step = "program";
      var vm = window[bg.globalName];
      if (!vm || !vm.a) throw new Error("the challenge program did not start");
      var signal = [];
      var proof = await new Promise(function(res, rej){
        try {
          vm.a(bg.program, function(snap){
            try { snap(function(x){ res(x); }, [undefined, undefined, signal, undefined]); }
            catch (e) { rej(e); }
          }, true, document.body, function(){}, [[],[]], undefined, false, undefined);
        } catch (e) { rej(e); }
        setTimeout(function(){ rej(new Error("the challenge did not answer")); }, 25000);
      });
      out.step = "answer";
      if (!signal.length) throw new Error("the challenge gave no token minter");
      var exchange = await fetch("https://jnn-pa.googleapis.com/${'$'}rpc/google.internal.waa.v1.Waa/GenerateIT", {
        method: "POST",
        headers: {
          "Content-Type": "application/json+protobuf",
          "x-goog-api-key": "AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw",
          "x-user-agent": "grpc-web-javascript/0.1"
        },
        body: JSON.stringify(["O43z0dpjhgX20SCx4KAo", proof])
      });
      out.step = "token " + exchange.status;
      var token = await exchange.json();
      if (!token || !token[0]) throw new Error("no integrity token");
      var raw = atob(String(token[0]).replace(/-/g, "+").replace(/_/g, "/"));
      var bytes = new Uint8Array(raw.length);
      for (var i = 0; i < raw.length; i++) bytes[i] = raw.charCodeAt(i);
      var minter = await signal[0](bytes);
      if (typeof minter !== "function") throw new Error("no minter");
      var minted = await minter(new TextEncoder().encode(vid));
      var text = "";
      for (var i = 0; i < minted.length; i++) text += String.fromCharCode(minted[i]);
      var pot = btoa(text).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+${'$'}/, "");
      out.step = "proof";
      var client = {clientName: "ANDROID_TESTSUITE", clientVersion: "1.9", androidSdkVersion: 30,
        osName: "Android", osVersion: "11", hl: "en", gl: "US"};
      if (visitor) client.visitorData = visitor;
      var answer = await fetch("https://www.youtube.com/youtubei/v1/player?prettyPrint=false", {
        method: "POST",
        headers: {"Content-Type": "application/json", "X-Youtube-Client-Name": "30", "X-Youtube-Client-Version": "1.9"},
        body: JSON.stringify({
          context: {client: client},
          videoId: vid,
          contentCheckOk: true,
          racyCheckOk: true,
          serviceIntegrityDimensions: {poToken: pot}
        })
      });
      out.step = "player " + answer.status;
      var player = await answer.json();
      var state = player.playabilityStatus || {};
      if (state.status !== "OK") {
        throw new Error((state.reason || state.status || "the video is not playable").slice(0, 200));
      }
      var formats = (player.streamingData && player.streamingData.adaptiveFormats) || [];
      var pick = null;
      for (var k = 0; k < formats.length; k++) { if (formats[k].itag === 140 && formats[k].url) { pick = formats[k]; break; } }
      if (!pick) for (var k = 0; k < formats.length; k++) { if (formats[k].itag === 139 && formats[k].url) { pick = formats[k]; break; } }
      if (!pick) throw new Error("the player named no sound with an address");
      var details = player.videoDetails || {};
      out.sound = {
        url: pick.url,
        mime: pick.mimeType || "audio/mp4",
        size: parseInt(pick.contentLength || "0", 10) || 0,
        title: details.title || "",
        author: details.author || "",
        seconds: parseInt(details.lengthSeconds || "0", 10) || 0
      };
      out.step = "done";
      out.state = "done";
    } catch (e) { stop(out.step, e); }
  })();
  return "started";
})()
"""
}
