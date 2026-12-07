package io.github.bqj6666.bluetunnel

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/** 帧格式: [type(1)][streamId(2)][len(4)][payload] */
object Frames {
    const val OPEN = 1
    const val DATA = 2
    const val CLOSE = 3
    const val OPEN_OK = 4
    const val OPEN_FAIL = 5
    const val PING = 6
    const val PONG = 7

    class Frame(val type: Int, val id: Int, val payload: ByteArray)

    @Synchronized
    @Throws(IOException::class)
    fun write(out: DataOutputStream, type: Int, id: Int, data: ByteArray?, len: Int) {
        out.writeByte(type)
        out.writeShort(id)
        out.writeInt(len)
        if (len > 0 && data != null) out.write(data, 0, len)
        out.flush()
    }

    @Throws(IOException::class)
    fun writeSmall(out: DataOutputStream, type: Int, id: Int, text: String) {
        val b = text.toByteArray(Charsets.UTF_8)
        write(out, type, id, b, b.size)
    }

    @Throws(IOException::class)
    fun read(input: DataInputStream): Frame {
        val type = input.readUnsignedByte()
        val id = input.readUnsignedShort()
        val len = input.readInt()
        if (len < 0 || len > 1 shl 20) throw IOException("bad len $len")
        val buf = ByteArray(len)
        input.readFully(buf)
        return Frame(type, id, buf)
    }
}
