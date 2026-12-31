package fx.stay5g.designsystem

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IconTest {
    @Test fun `every icon is 24 dp and has no theme colour of its own`() {
        val files = File("src/main/res/drawable").listFiles { file -> file.name.startsWith("ic_") }.orEmpty()
        assertEquals(27, files.size)
        files.forEach {
            val xml = it.readText()
            assertTrue(it.name, "android:width=\"24dp\"" in xml && "android:height=\"24dp\"" in xml)
            assertFalse("${it.name} needs AppCompat", "?attr" in xml)
        }
    }
}
