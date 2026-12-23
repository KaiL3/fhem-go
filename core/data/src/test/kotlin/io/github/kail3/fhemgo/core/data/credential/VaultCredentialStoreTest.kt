package io.github.kail3.fhemgo.core.data.credential

import io.github.kail3.fhemgo.core.data.InMemoryCredentialDao
import io.github.kail3.fhemgo.core.data.SoftwareCredentialVault
import io.github.kail3.fhemgo.core.data.database.CredentialEntity
import io.github.kail3.fhemgo.core.model.InstanceId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultCredentialStoreTest {

    private val dao = InMemoryCredentialDao()
    private val vault = SoftwareCredentialVault()
    private val store = VaultCredentialStore(dao, vault, Dispatchers.Unconfined)

    private val home = InstanceId("home")
    private val holiday = InstanceId("holiday")

    @Test
    fun `returns the saved password`() = runTest {
        store.savePassword(home, "pässwört€ 🔑".toCharArray())

        assertArrayEquals("pässwört€ 🔑".toCharArray(), store.loadPassword(home))
    }

    @Test
    fun `stores no plaintext`() = runTest {
        store.savePassword(home, "secret-value".toCharArray())

        val row = dao.rows.values.single()
        assertFalse(String(row.ciphertext, Charsets.ISO_8859_1).contains("secret-value"))
        assertEquals(VaultCredentialStore.FORMAT_VERSION, row.formatVersion)
    }

    @Test
    fun `refuses a ciphertext copied to another instance`() = runTest {
        store.savePassword(home, "secret".toCharArray())
        val row = dao.rows.values.single()
        dao.upsert(CredentialEntity(holiday.value, row.purpose, row.ciphertext, row.iv, row.keyAlias, row.formatVersion))

        assertNull(store.loadPassword(holiday))
        // The broken copy is dropped, the original still works.
        assertNull(dao.rows[holiday.value to row.purpose])
        assertArrayEquals("secret".toCharArray(), store.loadPassword(home))
    }

    @Test
    fun `forgets a password whose key is lost`() = runTest {
        store.savePassword(home, "secret".toCharArray())
        vault.dropKey()

        assertNull(store.loadPassword(home))
        assertTrue(dao.rows.isEmpty())
    }

    @Test
    fun `keeps a password written in an unknown format`() = runTest {
        store.savePassword(home, "secret".toCharArray())
        val row = dao.rows.values.single()
        dao.upsert(CredentialEntity(row.instanceId, row.purpose, row.ciphertext, row.iv, row.keyAlias, 99))

        assertNull(store.loadPassword(home))
        assertEquals(1, dao.rows.size)
    }

    @Test
    fun `deletes the secrets of one instance and counts the changes`() = runTest {
        store.savePassword(home, "a".toCharArray())
        store.savePassword(holiday, "b".toCharArray())
        assertEquals(1, store.revision(home).first())

        store.deleteAll(home)

        assertNull(store.loadPassword(home))
        assertArrayEquals("b".toCharArray(), store.loadPassword(holiday))
        assertEquals(2, store.revision(home).first())
        assertEquals(1, store.revision(holiday).first())
    }

    @Test
    fun `associated data cannot be shifted between fields`() {
        val first = VaultCredentialStore.associatedData(1, "a|b", "c")
        val second = VaultCredentialStore.associatedData(1, "a", "b|c")

        assertFalse(first.contentEquals(second))
    }
}
