package uk.hideapp.hide.core

import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject

/**
 * The 11 images written by the HIDE web and their index.json, copied from the tests of HIDE para
 * iPhone e iPad (HideCore/Tests/HideCoreTests/Fixtures/web at 9c5480f) into the test assets.
 */
internal object WebFixtures {
    private val assets = InstrumentationRegistry.getInstrumentation().context.assets

    fun file(name: String): ByteArray = assets.open("web/$name").use { it.readBytes() }

    val index: JSONObject by lazy { JSONObject(String(file("index.json"), Charsets.UTF_8)) }

    /** The labels of the three test identities: «remetente», «destinatario» and «terceira». */
    val testIdentities: List<String> get() = index.getJSONObject("testIdentities").keys().asSequence().filter { it != "warning" }.toList()

    /** The test identity named [label] in the index: its secret and public keys and its code. */
    fun testIdentity(label: String): JSONObject = index.getJSONObject("testIdentities").getJSONObject(label)

    /** The secret key of the test identity named [label]. */
    fun secretKey(label: String): ByteArray =
        testIdentity(label).getString("secretKey").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
