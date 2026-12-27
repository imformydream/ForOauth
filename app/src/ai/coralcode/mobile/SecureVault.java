package ai.coralcode.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Small encrypted preference store. Values are sealed with an AES-256-GCM key
 * that never leaves Android Keystore. There is deliberately no plaintext fallback.
 */
public final class SecureVault {
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String KEY_ALIAS = "coralcode.vault.aes.v1";
    private static final String PREFS = "coralcode_vault";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SharedPreferences prefs;
    private final Object lock = new Object();

    public SecureVault(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
        ks.load(null);
        KeyStore.Entry entry = ks.getEntry(KEY_ALIAS, null);
        if (entry instanceof KeyStore.SecretKeyEntry) {
            return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
        }
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE);
        KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build();
        generator.init(spec);
        return generator.generateKey();
    }

    public void putString(String name, String value) {
        synchronized (lock) {
            try {
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.ENCRYPT_MODE, key());
                byte[] iv = cipher.getIV();
                if (iv == null || iv.length != IV_BYTES) {
                    throw new IllegalStateException("Unexpected GCM IV");
                }
                byte[] plain = value.getBytes(StandardCharsets.UTF_8);
                byte[] sealed = cipher.doFinal(plain);
                byte[] bundle = new byte[iv.length + sealed.length];
                System.arraycopy(iv, 0, bundle, 0, iv.length);
                System.arraycopy(sealed, 0, bundle, iv.length, sealed.length);
                String encoded = Base64.encodeToString(bundle, Base64.NO_WRAP);
                if (!prefs.edit().putString(name, encoded).commit()) {
                    throw new IllegalStateException("Could not commit encrypted preference");
                }
            } catch (Exception e) {
                throw new VaultException("암호화된 저장소에 기록하지 못했습니다.", e);
            }
        }
    }

    /** Returns null when the value is absent or can no longer be decrypted. */
    public String getString(String name) {
        synchronized (lock) {
            String encoded = prefs.getString(name, null);
            if (encoded == null) return null;
            try {
                byte[] bundle = Base64.decode(encoded, Base64.NO_WRAP);
                if (bundle.length < IV_BYTES + 16) return null;
                byte[] iv = new byte[IV_BYTES];
                byte[] sealed = new byte[bundle.length - IV_BYTES];
                System.arraycopy(bundle, 0, iv, 0, IV_BYTES);
                System.arraycopy(bundle, IV_BYTES, sealed, 0, sealed.length);
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, iv));
                return new String(cipher.doFinal(sealed), StandardCharsets.UTF_8);
            } catch (Exception e) {
                return null;
            }
        }
    }

    public void remove(String name) {
        synchronized (lock) {
            prefs.edit().remove(name).commit();
        }
    }

    public static final class VaultException extends RuntimeException {
        public VaultException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
