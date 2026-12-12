package com.melonext.source

import android.util.Base64
import java.io.ByteArrayOutputStream
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 音源脚本用到的密码学 / 编解码工具。
 *
 * 全部在 `:app`（而不是 `:shared`）里：`android.util.Base64` 是 Android 的，
 * 别的封装还要自己写一遍。这些能力只给音源脚本用，不需要跨平台。
 *
 * 二进制在 JS 桥上是 **latin-1 字符串**（每个 char = 一个 byte）。这是 QuickJS 桥的
 * 现实约束：字符串是最可靠的传输类型，而 latin-1 能无损地把 0..255 装进一个 char。
 */
object LxCrypto {

    private val secureRandom = SecureRandom()

    // ---------------- Base64 / 文本 ----------------

    fun b64DecodeToBinary(b64: String): String {
        val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrElse { ByteArray(0) }
        return String(bytes, Charsets.ISO_8859_1)
    }

    fun binToBase64(bin: String): String =
        Base64.encodeToString(bin.toByteArray(Charsets.ISO_8859_1), Base64.NO_WRAP)

    fun utf8ToBinary(s: String): String = String(s.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1)

    fun binaryToUtf8(bin: String): String = String(bin.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8)

    // ---------------- 摘要 ----------------

    private fun digest(algorithm: String, text: String): String =
        MessageDigest.getInstance(algorithm)
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun md5(text: String): String = digest("MD5", text)

    fun sha1(text: String): String = digest("SHA-1", text)

    fun sha256(text: String): String = digest("SHA-256", text)

    fun hmacSha1(text: String, key: String): String {
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA1"))
        return mac.doFinal(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun randomBase64(size: Int): String {
        if (size <= 0) return ""
        val buf = ByteArray(size)
        secureRandom.nextBytes(buf)
        return Base64.encodeToString(buf, Base64.NO_WRAP)
    }

    // ---------------- AES ----------------

    /**
     * 模式字符串形如 `aes-128-ecb` / `aes-128-cbc` / `aes-256-cbc`。
     *
     * 密钥长度**以实际给的 key 为准**而不是解析出来的数字：有些源写 `aes-128-cbc`
     * 却传 32 字节的 key（服务端实际按 aes-256 解），按字符串截断反而会错。
     */
    fun aes(encrypt: Boolean, dataB64: String, mode: String, key: String, iv: String): String {
        val data = Base64.decode(dataB64, Base64.DEFAULT)
        val keyBytes = key.toByteArray(Charsets.UTF_8)
        val upper = mode.uppercase()
        val transformation = when {
            upper.contains("CBC") -> "AES/CBC/PKCS5Padding"
            upper.contains("CTR") -> "AES/CTR/NoPadding"
            upper.contains("GCM") -> "AES/GCM/NoPadding"
            else -> "AES/ECB/PKCS5Padding"
        }
        val cipher = Cipher.getInstance(transformation)
        val keySpec = SecretKeySpec(keyBytes, "AES")
        if (transformation.contains("ECB")) {
            cipher.init(if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE, keySpec)
        } else {
            val ivBytes = iv.toByteArray(Charsets.UTF_8)
            cipher.init(
                if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE,
                keySpec,
                IvParameterSpec(ivBytes),
            )
        }
        val result = cipher.doFinal(data)
        return Base64.encodeToString(result, Base64.NO_WRAP)
    }

    // ---------------- RSA ----------------

    /**
     * 公钥加密。
     *
     * 接受三种常见写法的公钥：带 `BEGIN PUBLIC KEY` 的 X.509、带 `BEGIN RSA PUBLIC KEY`
     * 的 PKCS#1（包成 X.509 再解析）、以及裸 base64。密钥常常直接写在脚本里，
     * 所以这里要宽容。
     */
    fun rsaEncrypt(dataB64: String, key: String): String {
        val data = Base64.decode(dataB64, Base64.DEFAULT)
        val body = key
            .replace(Regex("-----[^-]+-----"), "")
            .replace(Regex("\\s"), "")
        val der = Base64.decode(body, Base64.DEFAULT)
        val publicKey = runCatching {
            KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(der))
        }.getOrElse {
            // PKCS#1 → X.509：外面套一层 SubjectPublicKeyInfo 头
            KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(wrapPkcs1(der)))
        }
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, publicKey)
        return Base64.encodeToString(cipher.doFinal(data), Base64.NO_WRAP)
    }

    /** 把 PKCS#1 RSAPublicKey 包成 X.509 SubjectPublicKeyInfo。 */
    private fun wrapPkcs1(pkcs1: ByteArray): ByteArray {
        val algorithmId = byteArrayOf(
            0x30, 0x0d, 0x06, 0x09, 0x2a, 0x86.toByte(), 0x48, 0x86.toByte(),
            0xf7.toByte(), 0x0d, 0x01, 0x01, 0x01, 0x05, 0x00,
        )
        val bitString = byteArrayOf(0x03) + derLength(pkcs1.size + 1) + byteArrayOf(0x00) + pkcs1
        val body = algorithmId + bitString
        return byteArrayOf(0x30) + derLength(body.size) + body
    }

    private fun derLength(len: Int): ByteArray = when {
        len < 0x80 -> byteArrayOf(len.toByte())
        len < 0x100 -> byteArrayOf(0x81.toByte(), len.toByte())
        else -> byteArrayOf(0x82.toByte(), (len shr 8).toByte(), (len and 0xff).toByte())
    }

    // ---------------- zlib ----------------

    fun zlibInflate(b64: String): String {
        val data = Base64.decode(b64, Base64.DEFAULT)
        val inflater = Inflater(false)
        inflater.setInput(data)
        val out = ByteArrayOutputStream(data.size * 4)
        val buf = ByteArray(8192)
        try {
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                }
                out.write(buf, 0, n)
            }
        } finally {
            inflater.end()
        }
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    fun zlibDeflate(b64: String): String {
        val data = Base64.decode(b64, Base64.DEFAULT)
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, false)
        deflater.setInput(data)
        deflater.finish()
        val out = ByteArrayOutputStream(data.size)
        val buf = ByteArray(8192)
        try {
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                out.write(buf, 0, n)
            }
        } finally {
            deflater.end()
        }
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
