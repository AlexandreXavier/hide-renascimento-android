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
}
