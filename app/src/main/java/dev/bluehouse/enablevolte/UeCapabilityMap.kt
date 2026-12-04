package dev.bluehouse.enablevolte

import java.io.ByteArrayOutputStream

/**
 * The modem's network-to-capability table, `/vendor/firmware/uecapconfig/ap_plmn_mapping.binarypb`.
 *
 * Pixel 9/10-class modems ask the AP daemon `shared_modem_platform` for a capability file chosen by
 * the SIM's network. This table maps networks (PLMNs) to a profile name such as `IN_GEN`; the daemon
 * then loads `<NAME>_<hash>.binarypb`. A network missing from the table falls back to a platform
 * default that, on the Pixel 10 Pro XL in Sri Lanka, lists no EN-DC 5G band combinations, so the
 * phone never tells the tower it can do 5G. Verified with modem DM logs on 2026-12-03.
 *
 * Wire format: repeated field 1 = entry { repeated 1: PLMN (varint), 2: id (varint), 3: name }.
 * A PLMN is three BCD bytes: (MCC2<<4|MCC1), (MNC3<<4|MCC3), (MNC2<<4|MNC1); nibble F is a wildcard
 * (or an absent third MNC digit).
 */
object UeCapabilityMap {
    data class Entry(val plmns: List<Long>, val id: Long, val name: String)

    /** The profile verified to carry n78 EN-DC combinations for Sri Lankan networks. */
    const val TARGET_PROFILE = "IN_GEN"

    /** Countries where adding the network to [TARGET_PROFILE] was verified on air. */
    val VALIDATED_MCCS = setOf("413")

    fun parse(bytes: ByteArray): List<Entry> {
        val out = mutableListOf<Entry>()
        var i = 0
        while (i < bytes.size) {
            val (key, afterKey) = varint(bytes, i)
            require(key == 0x0AL) { "Unexpected top-level field ${key ushr 3} wire ${key and 7}" }
            val (length, start) = varint(bytes, afterKey)
            val end = start + length.toInt()
            require(length >= 0 && end <= bytes.size) { "Truncated entry" }
            val plmns = mutableListOf<Long>()
            var id: Long? = null
            var name: String? = null
            var j = start
            while (j < end) {
                val (k, afterK) = varint(bytes, j)
                when (k) {
                    0x08L -> varint(bytes, afterK).also { plmns += it.first; j = it.second }
                    0x10L -> varint(bytes, afterK).also { id = it.first; j = it.second }
                    0x1AL -> {
                        val (n, s) = varint(bytes, afterK)
                        require(s + n.toInt() <= end) { "Truncated name" }
                        name = String(bytes, s, n.toInt(), Charsets.UTF_8)
                        j = s + n.toInt()
                    }
                    else -> throw IllegalArgumentException("Unexpected entry field ${k ushr 3}")
                }
            }
            require(j == end) { "Entry overran its length" }
            out += Entry(plmns, requireNotNull(id) { "Entry without id" }, requireNotNull(name) { "Entry without name" })
            i = end
        }
        return out
    }

    fun encode(entries: List<Entry>): ByteArray {
        val out = ByteArrayOutputStream()
        for (entry in entries) {
            val body = ByteArrayOutputStream()
            entry.plmns.forEach { body.write(0x08); writeVarint(body, it) }
            body.write(0x10); writeVarint(body, entry.id)
            val name = entry.name.toByteArray(Charsets.UTF_8)
            body.write(0x1A); writeVarint(body, name.size.toLong()); body.write(name)
            out.write(0x0A); writeVarint(out, body.size().toLong()); body.writeTo(out)
        }
        return out.toByteArray()
    }

    /** Encodes an MCC and MNC; a null MNC gives the MCC-wide wildcard (e.g. 413 -> 0x14F3FF). */
    fun encodePlmn(mcc: String, mnc: String?): Long {
        require(mcc.length == 3 && mcc.all { it.isDigit() }) { "Invalid MCC '$mcc'" }
        require(mnc == null || (mnc.length in 2..3 && mnc.all { it.isDigit() })) { "Invalid MNC '$mnc'" }
        val m = mcc.map { it - '0' }
        val n = mnc?.map { it - '0' } ?: listOf(0xF, 0xF, 0xF)
        val mnc3 = if (n.size == 3) n[2] else 0xF
        val b1 = (m[1] shl 4) or m[0]
        val b2 = (mnc3 shl 4) or m[2]
        val b3 = (n[1] shl 4) or n[0]
        return ((b1 shl 16) or (b2 shl 8) or b3).toLong()
    }

    /** MCC-MNC text with F for wildcard digits, e.g. "413-FFF" or "262-01". */
    fun describePlmn(value: Long): String {
        val v = value.toInt()
        val b1 = (v ushr 16) and 0xFF
        val b2 = (v ushr 8) and 0xFF
        val b3 = v and 0xFF
        val digits = listOf(b1 and 15, b1 ushr 4, b2 and 15, b3 and 15, b3 ushr 4, b2 ushr 4)
        val text = digits.joinToString("") { "%X".format(it) }
        val mnc = text.substring(3)
        return text.substring(0, 3) + "-" + if (mnc == "FFF") mnc else mnc.removeSuffix("F")
    }

    /** True when [pattern] covers [plmn]: every nibble equal or wildcard F. */
    fun matches(pattern: Long, plmn: Long): Boolean {
        for (shift in 0 until 24 step 4) {
            val p = (pattern ushr shift) and 0xF
            if (p != 0xFL && p != (plmn ushr shift) and 0xF) return false
        }
        return true
    }

    /** The first profile whose PLMN list covers this network, as the daemon walks the table in order. */
    fun profileFor(entries: List<Entry>, mcc: String, mnc: String): Entry? {
        val plmn = encodePlmn(mcc, mnc)
        return entries.firstOrNull { entry -> entry.plmns.any { matches(it, plmn) } }
    }

    /**
     * Returns the table with each MCC-wide wildcard added to [profile]. The original must
     * re-encode byte for byte, so nothing the parser does not understand is ever rewritten.
     */
    fun withCountries(original: ByteArray, mccs: Collection<String>, profile: String = TARGET_PROFILE): ByteArray {
        val entries = parse(original)
        check(encode(entries).contentEquals(original)) { "The capability table did not re-encode identically; it was left unchanged." }
        val index = entries.indexOfFirst { it.name == profile }
        check(index >= 0) { "This firmware has no $profile capability profile." }
        val additions = mccs.distinct().map { encodePlmn(it, null) }
            .filter { wildcard -> entries.none { e -> e.plmns.any { it == wildcard } } }
        check(additions.isNotEmpty()) { "These networks are already listed in the capability table." }
        val updated = entries.toMutableList()
        updated[index] = entries[index].copy(plmns = entries[index].plmns + additions)
        val bytes = encode(updated)
        check(parse(bytes)[index].plmns.takeLast(additions.size) == additions) { "The patched table did not verify." }
        return bytes
    }

    private fun varint(bytes: ByteArray, start: Int): Pair<Long, Int> {
        var result = 0L
        var shift = 0
        var i = start
        while (true) {
            require(i < bytes.size && shift < 64) { "Truncated varint" }
            val b = bytes[i++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return result to i
            shift += 7
        }
    }

    private fun writeVarint(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while (true) {
            val b = (v and 0x7F).toInt()
            v = v ushr 7
            if (v == 0L) {
                out.write(b)
                return
            }
            out.write(b or 0x80)
        }
    }
}
