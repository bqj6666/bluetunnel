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
    const val MAX_FRAME_LEN = 1 shl 20

    class Frame(val type: Int, val id: Int, val payload: ByteArray)

    @Throws(IOException::class)
    fun write(out: DataOutputStream, type: Int, id: Int, data: ByteArray?, len: Int) {
        val safeLen = if (data == null || len <= 0) 0 else len
        if (safeLen > MAX_FRAME_LEN) throw IOException("frame too large: $safeLen")
        synchronized(out) {
            out.writeByte(type)
            out.writeShort(id)
            out.writeInt(safeLen)
            if (safeLen > 0 && data != null) out.write(data, 0, safeLen)
            out.flush()
        }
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
        if (len < 0 || len > MAX_FRAME_LEN) throw IOException("bad len $len")
        val buf = ByteArray(len)
        input.readFully(buf)
        return Frame(type, id, buf)
    }
}
