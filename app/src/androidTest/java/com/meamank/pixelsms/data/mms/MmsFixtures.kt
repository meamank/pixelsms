package com.meamank.pixelsms.data.mms

import java.io.ByteArrayOutputStream

/** Small encoded WAP/MMS PDUs, decoded by the real codec rather than mock PDU objects. */
internal object MmsFixtures {
    const val SENDER = "+12025550123"
    const val SELF = "+12025550999"
    val image = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 1, 2, 3)

    fun notice(transaction: String = "transaction-1", relativeExpiry: Int = 3600,
        location: String = "http://mms.carrier.invalid/message-1"): ByteArray = bytes {
        octets(0x8c, 0x82, 0x98); text(transaction)
        octets(0x8d, 0x92); from(SENDER)
        octets(0x8a, 0x80, 0x8e); longValue(1024)
        val expiry = bytes { octets(0x81); longValue(relativeExpiry.toLong()) }
        octets(0x88, expiry.size); write(expiry)
        octets(0x83); text(location)
    }

    fun retrieved(): ByteArray = bytes {
        octets(0x8c, 0x84, 0x8d, 0x92, 0x85); longValue(1700000000)
        from(SENDER)
        octets(0x97); text(SELF)
        octets(0x97); text("+12025550456")
        octets(0x8b); text("message-1")
        octets(0x84); text("application/vnd.wap.multipart.related")
        octets(2)
        part("text/plain", "text.txt", "Hello from MMS".toByteArray())
        part("image/png", "picture.png", image)
    }

    fun report(): ByteArray = bytes {
        octets(0x8c, 0x86, 0x8d, 0x92, 0x85); longValue(1700000000)
        octets(0x8b); text("message-1")
        octets(0x97); text(SENDER)
        octets(0x95, 0x81)
    }

    fun readReport(): ByteArray = bytes {
        octets(0x8c, 0x88, 0x8d, 0x92, 0x85); longValue(1700000000)
        octets(0x8b); text("message-1")
        from(SENDER)
        octets(0x97); text(SELF)
        octets(0x9b, 0x80)
    }

    private fun ByteArrayOutputStream.from(address: String) {
        val value = bytes { octets(0x80); text(address) }
        octets(0x89, value.size); write(value)
    }
    private fun ByteArrayOutputStream.part(type: String, name: String, data: ByteArray) {
        val header = bytes { text(type); octets(0x8e); text(name) }
        uint(header.size); uint(data.size); write(header); write(data)
    }
    private fun ByteArrayOutputStream.text(value: String) { write(value.toByteArray()); write(0) }
    private fun ByteArrayOutputStream.octets(vararg values: Int) { values.forEach(::write) }
    private fun ByteArrayOutputStream.longValue(value: Long) {
        var size = 1
        while (size < 8 && value ushr (size * 8) != 0L) size++
        write(size)
        for (shift in size - 1 downTo 0) write((value ushr (shift * 8)).toInt() and 255)
    }
    private fun ByteArrayOutputStream.uint(value: Int) {
        val groups = mutableListOf(value and 127)
        var remaining = value ushr 7
        while (remaining > 0) { groups.add(0, (remaining and 127) or 128); remaining = remaining ushr 7 }
        groups.forEach(::write)
    }
    private fun bytes(block: ByteArrayOutputStream.() -> Unit) = ByteArrayOutputStream().apply(block).toByteArray()
}
