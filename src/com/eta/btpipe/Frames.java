package com.eta.btpipe;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** 帧格式: [type(1)][streamId(2)][len(4)][payload] */
final class Frames {
    static final int OPEN = 1;      // payload = "host:port"
    static final int DATA = 2;
    static final int CLOSE = 3;
    static final int OPEN_OK = 4;
    static final int OPEN_FAIL = 5;
    static final int PING = 6;
    static final int PONG = 7;

    static synchronized void write(DataOutputStream out, int type, int id, byte[] data, int len) throws IOException {
        out.writeByte(type);
        out.writeShort(id);
        out.writeInt(len);
        if (len > 0) out.write(data, 0, len);
        out.flush();
    }

    static synchronized void writeSmall(DataOutputStream out, int type, int id, String text) throws IOException {
        byte[] b = text.getBytes("UTF-8");
        write(out, type, id, b, b.length);
    }

    static final class Frame {
        int type;
        int id;
        byte[] payload;
    }

    static Frame read(DataInputStream in) throws IOException {
        int type = in.readUnsignedByte();
        int id = in.readUnsignedShort();
        int len = in.readInt();
        if (len < 0 || len > 1 << 20) throw new IOException("bad len " + len);
        byte[] buf = new byte[len];
        in.readFully(buf);
        Frame f = new Frame();
        f.type = type;
        f.id = id;
        f.payload = buf;
        return f;
    }

    private Frames() {}
}
