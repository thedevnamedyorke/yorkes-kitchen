package com.yorkeskitchen.core;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** Packs JSON small enough for a QR code: "YK1:" + base64url(deflate(json)). */
public final class Transfer {
    public static final String PREFIX = "YK1:";
    /** A QR code holds about 2,900 characters at low error correction; stay well under. */
    public static final int QR_LIMIT = 2200;

    private Transfer() {}

    public static String pack(String json) {
        byte[] input = json.getBytes(StandardCharsets.UTF_8);
        Deflater d = new Deflater(Deflater.BEST_COMPRESSION);
        d.setInput(input);
        d.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        while (!d.finished()) out.write(buf, 0, d.deflate(buf));
        d.end();
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
    }

    public static String unpack(String code) {
        if (code == null || !code.startsWith(PREFIX)) {
            throw new IllegalArgumentException("That QR code isn't from Yorke's Kitchen");
        }
        byte[] data = Base64.getUrlDecoder().decode(code.substring(PREFIX.length()));
        Inflater inf = new Inflater();
        inf.setInput(data);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        try {
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                out.write(buf, 0, n);
            }
        } catch (DataFormatException e) {
            throw new IllegalArgumentException("That QR code is damaged", e);
        } finally {
            inf.end();
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
