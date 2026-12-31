package app.layerdecode;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Per-device credential. Never pass a decrypted key back to a view, bundle, or intent. */
final class AiStore {
    private static final String PREFS = "layerdecode.ai";
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String ALIAS = "app.layerdecode.ai.v1";
    private static final String TRANSFORM = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean enabled(Context context) {
        return prefs(context).getBoolean("enabled", false);
    }

    static AiConfig config(Context context) {
        SharedPreferences p = prefs(context);
        if (!p.contains("endpoint")) return null;
        try {
            return new AiConfig(AiConfig.Protocol.valueOf(p.getString("protocol", "")),
                    p.getString("endpoint", ""), p.getString("model", ""));
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    static boolean hasKey(Context context) {
        return prefs(context).contains("sealed");
    }

    static boolean canReuse(Context context, AiConfig target) {
        AiConfig saved = config(context);
        return !hasKey(context) || saved != null && saved.base.equals(target.base);
    }

    // All key operations and blocking writes run off the UI thread.
    static synchronized void save(Context context, AiConfig target, String replacement)
            throws GeneralSecurityException, IOException {
        SharedPreferences.Editor edit = prefs(context).edit();
        if (target == null) {
            edit.putBoolean("enabled", false);
        } else {
            if (!replacement.isEmpty()) {
                if (!AiConfig.validKey(replacement)) throw new GeneralSecurityException();
                edit.putString("sealed", seal(target, replacement));
            } else if (!canReuse(context, target)) {
                throw new GeneralSecurityException();
            }
            edit.putString("endpoint", target.endpoint).putString("protocol", target.protocol.name())
                    .putString("model", target.model).putBoolean("enabled", true);
        }
        if (!edit.commit()) throw new IOException();
    }

    static synchronized void clear(Context context) throws GeneralSecurityException, IOException {
        boolean ok = prefs(context).edit().clear().commit();
        KeyStore store = open();
        if (store.containsAlias(ALIAS)) store.deleteEntry(ALIAS);
        if (!ok) throw new IOException();
    }

    static synchronized String credential(Context context, AiConfig target, String replacement, boolean test)
            throws GeneralSecurityException, IOException {
        if (!test && (!enabled(context) || !target.sameTarget(config(context)))) {
            throw new GeneralSecurityException();
        }
        if (test && !replacement.isEmpty() && AiConfig.validKey(replacement)) return replacement;
        if (!canReuse(context, target)) throw new GeneralSecurityException();
        String stored = prefs(context).getString("sealed", null);
        if (stored == null) return "";
        byte[] data = Base64.decode(stored, Base64.NO_WRAP);
        if (data.length <= IV_BYTES + 16) throw new GeneralSecurityException();
        SecretKey secret = (SecretKey) open().getKey(ALIAS, null);
        if (secret == null) throw new GeneralSecurityException();
        Cipher cipher = Cipher.getInstance(TRANSFORM);
        cipher.init(Cipher.DECRYPT_MODE, secret, new GCMParameterSpec(128, data, 0, IV_BYTES));
        cipher.updateAAD(target.base.getBytes(StandardCharsets.UTF_8));
        String key = new String(cipher.doFinal(data, IV_BYTES, data.length - IV_BYTES), StandardCharsets.UTF_8);
        if (!AiConfig.validKey(key)) throw new GeneralSecurityException();
        return key;
    }

    private static KeyStore open() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance(KEYSTORE);
        store.load(null);
        return store;
    }

    private static String seal(AiConfig target, String value) throws GeneralSecurityException, IOException {
        SecretKey secret = (SecretKey) open().getKey(ALIAS, null);
        if (secret == null) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
            generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build());
            secret = generator.generateKey();
        }
        Cipher cipher = Cipher.getInstance(TRANSFORM);
        cipher.init(Cipher.ENCRYPT_MODE, secret);
        cipher.updateAAD(target.base.getBytes(StandardCharsets.UTF_8));
        byte[] iv = cipher.getIV();
        if (iv.length != IV_BYTES) throw new GeneralSecurityException();
        byte[] ciphertext = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
        byte[] data = Arrays.copyOf(iv, iv.length + ciphertext.length);
        System.arraycopy(ciphertext, 0, data, iv.length, ciphertext.length);
        return Base64.encodeToString(data, Base64.NO_WRAP);
    }
}
