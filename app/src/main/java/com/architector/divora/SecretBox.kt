package com.architector.divora
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal object SecretBox {
    private const val alias = "divora_pixel_cloud"
    @Synchronized private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias,null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance("AES","AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
    fun seal(s:String):String {
        if(s.isEmpty()) return ""
        val c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE,key())
        return listOf(c.iv,c.doFinal(s.toByteArray(Charsets.UTF_8))).joinToString("."){Base64.encodeToString(it,Base64.NO_WRAP)}
    }
    fun open(s:String):String = runCatching {
        if(s.isEmpty()) return ""
        val v=s.split('.'); val c=Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,Base64.decode(v[0],Base64.NO_WRAP)))
        String(c.doFinal(Base64.decode(v[1],Base64.NO_WRAP)),Charsets.UTF_8)
    }.getOrDefault("")
}
