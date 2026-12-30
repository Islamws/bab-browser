package com.islamws.bab

import java.security.MessageDigest

/**
 * HTTP Digest logins (RFC 7616), for the servers that will not take the plain
 * Basic kind. The password never goes on the wire: only a hash made with the
 * server's one-time number does.
 */
object DigestAuth {

    data class Challenge(
        val realm: String,
        val nonce: String,
        val qop: String?,
        val opaque: String?,
        val algorithm: String
    )

    /** The parts of `WWW-Authenticate: Digest …`, or null when it is not Digest. */
    fun parse(header: String?): Challenge? {
        val text = header?.trim() ?: return null
        if (!text.regionMatches(0, "Digest", 0, 6, ignoreCase = true)) return null
        val params = HashMap<String, String>()
        Regex("(\\w+)\\s*=\\s*(\"([^\"]*)\"|[^,\\s]+)").findAll(text.substring(6)).forEach { m ->
            val key = m.groupValues[1].lowercase()
            val value = if (m.groupValues[3].isNotEmpty() || m.groupValues[2].startsWith("\"")) m.groupValues[3] else m.groupValues[2]
            params[key] = value
        }
        val nonce = params["nonce"] ?: return null
        val qop = params["qop"]?.split(',')?.map { it.trim() }?.firstOrNull { it == "auth" }
            ?: params["qop"]?.split(',')?.map { it.trim() }?.firstOrNull()
        return Challenge(params["realm"] ?: "", nonce, qop, params["opaque"], params["algorithm"] ?: "MD5")
    }

    private fun hash(algorithm: String, text: String): String {
        val name = if (algorithm.uppercase().startsWith("SHA-256")) "SHA-256" else "MD5"
        val bytes = MessageDigest.getInstance(name).digest(text.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /** The Authorization header for one request. */
    fun header(
        user: String,
        password: String,
        method: String,
        uri: String,
        challenge: Challenge,
        nc: Int,
        cnonce: String
    ): String {
        val algorithm = challenge.algorithm
        val sess = algorithm.uppercase().endsWith("-SESS")
        var ha1 = hash(algorithm, user + ":" + challenge.realm + ":" + password)
        if (sess) ha1 = hash(algorithm, ha1 + ":" + challenge.nonce + ":" + cnonce)
        val ha2 = hash(algorithm, "$method:$uri")
        val count = "%08x".format(nc)
        val response = if (challenge.qop != null) {
            hash(algorithm, ha1 + ":" + challenge.nonce + ":" + count + ":" + cnonce + ":" + challenge.qop + ":" + ha2)
        } else {
            hash(algorithm, ha1 + ":" + challenge.nonce + ":" + ha2)
        }
        val out = StringBuilder("Digest ")
        out.append("username=\"").append(user.replace("\"", "\\\"")).append("\", ")
        out.append("realm=\"").append(challenge.realm).append("\", ")
        out.append("nonce=\"").append(challenge.nonce).append("\", ")
        out.append("uri=\"").append(uri).append("\", ")
        if (challenge.qop != null) {
            out.append("qop=").append(challenge.qop).append(", ")
            out.append("nc=").append(count).append(", ")
            out.append("cnonce=\"").append(cnonce).append("\", ")
        }
        out.append("response=\"").append(response).append("\"")
        if (challenge.opaque != null) out.append(", opaque=\"").append(challenge.opaque).append("\"")
        if (!algorithm.equals("MD5", ignoreCase = true)) out.append(", algorithm=").append(algorithm)
        return out.toString()
    }

    /** The path and query a request names, which is what the hash is taken over. */
    fun uriOf(url: String): String = try {
        val u = java.net.URI(url)
        (u.rawPath?.ifEmpty { "/" } ?: "/") + (u.rawQuery?.let { "?$it" } ?: "")
    } catch (e: Exception) {
        "/"
    }
}
