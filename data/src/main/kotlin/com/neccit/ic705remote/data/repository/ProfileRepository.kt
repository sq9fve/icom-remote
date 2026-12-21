package com.neccit.ic705remote.data.repository

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.neccit.ic705remote.data.db.dao.ProfileDao
import com.neccit.ic705remote.data.db.entity.Profile
import kotlinx.coroutines.flow.Flow
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val IV_SIZE = 12

@Singleton
class ProfileRepository @Inject constructor(
    private val dao: ProfileDao,
) {
    private val keyAlias = "ic705_profile_key"

    fun getAllProfiles(): Flow<List<Profile>> = dao.getAllProfiles()

    suspend fun getById(id: Long): Profile? = dao.getById(id)

    suspend fun create(profile: Profile, password: String): Long =
        dao.insert(profile.copy(encryptedPassword = encrypt(password)))

    /** Keeps the stored password when [newPassword] is null. */
    suspend fun update(profile: Profile, newPassword: String?) = dao.update(
        if (newPassword == null) profile else profile.copy(encryptedPassword = encrypt(newPassword))
    )

    suspend fun delete(profile: Profile) = dao.delete(profile)

    suspend fun updateLastConnected(id: Long) = dao.updateLastConnected(id, System.currentTimeMillis())

    /**
     * Null if the password can't be recovered, e.g. after restoring a backup on another phone:
     * the Keystore key never leaves the device it was created on.
     */
    fun decryptPassword(profile: Profile): String? {
        if (profile.encryptedPassword.isEmpty()) return ""
        return try {
            val combined = Base64.getDecoder().decode(profile.encryptedPassword)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, combined, 0, IV_SIZE))
            String(cipher.doFinal(combined, IV_SIZE, combined.size - IV_SIZE), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    // Failures propagate: silently storing the password in plain text is not an option.
    private fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(cipher.iv + encrypted)
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").also { it.load(null) }
        if (ks.containsAlias(keyAlias)) {
            return (ks.getEntry(keyAlias, null) as KeyStore.SecretKeyEntry).secretKey
        }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return kg.generateKey()
    }
}
