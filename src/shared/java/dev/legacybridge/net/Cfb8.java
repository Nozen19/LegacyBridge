package dev.legacybridge.net;

import io.netty.buffer.ByteBuf;
import java.security.GeneralSecurityException;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** AES/CFB8 stream cipher that reuses its byte arrays instead of allocating one per packet. */
final class Cfb8 {
    private final Cipher cipher;
    private byte[] input = new byte[512];
    private byte[] output = new byte[512];

    Cfb8(byte[] secret, boolean encrypt) {
        try {
            cipher = Cipher.getInstance("AES/CFB8/NoPadding");
            cipher.init(encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,
                    new SecretKeySpec(secret, "AES"), new IvParameterSpec(secret));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    void apply(ByteBuf buf) {
        int length = buf.readableBytes();
        if (length == 0) {
            return;
        }
        if (length > input.length) {
            input = new byte[length];
            output = new byte[length];
        }
        int index = buf.readerIndex();
        buf.getBytes(index, input, 0, length);
        try {
            int written = cipher.update(input, 0, length, output, 0);
            if (written > 0) {
                buf.setBytes(index, output, 0, written);
            }
        } catch (javax.crypto.ShortBufferException e) {
            throw new IllegalStateException(e);
        }
    }
}
