package com.neccit.ic705remote.data.repository

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.neccit.ic705remote.data.db.dao.ProfileDao
import com.neccit.ic705remote.data.db.entity.Profile
import kotlinx.coroutines.flow.Flow
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.security.KeyStore

@Singleton
class ProfileRepository @Inject constructor(
    private val dao: ProfileDao,
) {
    private val keyAlias = "ic705_profile_key"

    fun getAllProfiles(): Flow<List<Profile>> = dao.getAllProfiles()

    suspend fun getById(id: Long): Profile? = dao.getById(id)

    suspend fun getDefault(): Profile? = dao.getDefault()

    suspend fun save(profile: Profile): Long {
        val secured = profile.copy(encryptedPassword = encryptPassword(profile.encryptedPassword))
        return dao.insert(secured)
    }

    suspend fun update(profile: Profile) {
        val secured = profile.copy(encryptedPassword = encryptPassword(profile.encryptedPassword))
        dao.update(secured)
    }

    suspend fun delete(profile: Profile) = dao.delete(profile)

    suspend fun setDefault(id: Long) = dao.setDefaultProfile(id)

    suspend fun updateLastConnected(id: Long) = dao.updateLastConnected(id, System.currentTimeMillis())

    fun decryptPassword(profile: Profile): String = decryptPassword(profile.encryptedPassword)

    private fun encryptPassword(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        return try {
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val combined = iv + encrypted
            Base64.getEncoder().encodeToString(combined)
        } catch (_: Exception) {
            plaintext
        }
    }

    private fun decryptPassword(ciphertext: String): String {
        if (ciphertext.isEmpty()) return ""
        return try {
            val combined = Base64.getDecoder().decode(ciphertext)
            val iv = combined.copyOfRange(0, 12)
            val data = combined.copyOfRange(12, combined.size)
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (_: Exception) {
            ciphertext
        }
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
