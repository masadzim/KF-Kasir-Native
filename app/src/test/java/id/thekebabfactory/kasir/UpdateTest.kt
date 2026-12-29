package id.thekebabfactory.kasir

import id.thekebabfactory.kasir.update.UpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateTest {

    @Test
    fun parseVersionJson() {
        val info = UpdateManager.parseUpdateJson(
            """{"versionCode":3,"versionName":"1.2.0","apkUrl":"https://example.com/KF-Kasir.apk","notes":"Perbaikan","mandatory":true,"sha256":"abc"}"""
        )
        assertEquals(3, info?.versionCode)
        assertEquals("1.2.0", info?.versionName)
        assertTrue(info?.mandatory == true)
        assertTrue(info != null && UpdateManager.isNewer(info, 2))
        assertFalse(info != null && UpdateManager.isNewer(info, 3))
    }

    @Test
    fun parseRejectsInvalid() {
        assertNull(UpdateManager.parseUpdateJson("bukan json"))
        assertNull(UpdateManager.parseUpdateJson("""{"versionCode":0,"apkUrl":"https://x/y.apk"}"""))
        assertNull(UpdateManager.parseUpdateJson("""{"versionCode":3,"apkUrl":"http://x/y.apk"}"""))
    }
}
