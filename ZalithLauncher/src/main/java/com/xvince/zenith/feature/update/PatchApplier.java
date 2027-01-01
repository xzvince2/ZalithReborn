package com.xvince.zenith.feature.update;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;

/** Rebuilds a release APK from the installed one and a patch made by scripts/make-patch.py */
public final class PatchApplier {
    private static final byte[] MAGIC = "ZLPATCH1".getBytes();

    private PatchApplier() {}

    /** @throws IOException if the patch is not for this APK, or the result is not the release */
    public static void apply(File installed, File patch, File output) throws IOException {
        try (DataInputStream header = new DataInputStream(new BufferedInputStream(new FileInputStream(patch)))) {
            byte[] magic = new byte[MAGIC.length];
            byte[] oldHash = new byte[32];
            byte[] newHash = new byte[32];
            header.readFully(magic);
            if (!Arrays.equals(magic, MAGIC)) throw new IOException("Not a patch file");
            header.readFully(oldHash);
            header.readFully(newHash);
            long size = header.readLong();
            if (!Arrays.equals(oldHash, hash(installed))) throw new IOException("The patch is for another APK");

            MessageDigest digest = sha256();
            byte[] buffer = new byte[1 << 16];
            long written = 0;
            try (DataInputStream ops = new DataInputStream(new GZIPInputStream(header));
                 RandomAccessFile old = new RandomAccessFile(installed, "r");
                 OutputStream out = new BufferedOutputStream(new FileOutputStream(output))) {
                int op;
                while ((op = ops.readUnsignedByte()) != 2) {
                    if (op != 0 && op != 1) throw new IOException("Damaged patch");
                    if (op == 1) old.seek(ops.readLong());
                    int left = ops.readInt();
                    written += left;
                    if (left < 0 || written > size) throw new IOException("Damaged patch");
                    while (left > 0) {
                        int count = Math.min(left, buffer.length);
                        if (op == 0) ops.readFully(buffer, 0, count);
                        else old.readFully(buffer, 0, count);
                        out.write(buffer, 0, count);
                        digest.update(buffer, 0, count);
                        left -= count;
                    }
                }
            }
            if (written != size || !Arrays.equals(newHash, digest.digest())) {
                throw new IOException("The patched APK does not match the release");
            }
        }
    }

    private static byte[] hash(File file) throws IOException {
        MessageDigest digest = sha256();
        byte[] buffer = new byte[1 << 16];
        try (InputStream in = new FileInputStream(file)) {
            int count;
            while ((count = in.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        return digest.digest();
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
