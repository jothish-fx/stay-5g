package fx.stay5g.network.adb

import java.math.BigInteger
import java.security.KeyFactory
import java.security.interfaces.RSAPublicKey
import java.security.spec.RSAPublicKeySpec
import org.junit.Assert.assertEquals
import org.junit.Test

class AdbKeyTest {
    /** Both made with `adb keygen` and `adb pubkey`. */
    @Test
    fun writesThePublicKeyAsAdbDoes() {
        val spec = RSAPublicKeySpec(BigInteger(MODULUS, 16), BigInteger.valueOf(65537))
        val key = KeyFactory.getInstance("RSA").generatePublic(spec) as RSAPublicKey

        assertEquals(WRITTEN, key.toAdbFormat())
    }

    private companion object {
        const val MODULUS =
            "bad6a5bb300f1fd3f13977bd6b378b584c0a0d74829b6b1c21983eaf04f41999ba6e299cbb6c375fa349bf30732725b6f47e" +
            "a2f6367ce6b2440b22cd876a6d8537001bdca2e79a2d2b9ecc7fb57ddbb96646640c1bb4b6626da0cee104afbc6c036c2b51" +
            "dc16bc66dfeb464e3a400fef19d5ca014c283b271c4c6f04680fbbd38b9fe0f48e72c4f7ad58c97b85fceb0bc68992b12de2" +
            "ad97e958a2aa29dc4854e751c519331f1b31f7dd5f91c4638ff1e20f2cfb1ffb5c52c650e189ce12783ce803b8d1e4e081e2" +
            "c711e2bd8403c9366d29e3184ef05b23f419f3b202f97db9b56b37521b1905213cc0512cd71337959d0a23fa35a6fcadc451" +
            "628313e6438b"
        const val WRITTEN =
            "QAAAAN0zqZSLQ+YTg2JRxK38pjX6IwqdlTcT1yxRwDwhBRkbUjdrtbl9+QKy8xn0I1vwThjjKW02yQOEveIRx+KB4OTRuAPoPHgS" +
            "zonhUMZSXPsf+ywP4vGPY8SRX933MRsfMxnFUedUSNwpqqJY6Zet4i2xkonGC+v8hXvJWK33xHKO9OCfi9O7D2gEb0wcJzsoTAHK" +
            "1RnvD0A6Tkbr32a8FtxRK2wDbLyvBOHOoG1itrQbDGRGZrnbfbV/zJ4rLZrnotwbADeFbWqHzSILRLLmfDb2on70tiUnczC/SaNf" +
            "N2y7nCluupkZ9ASvPpghHGubgnQNCkxYizdrvXc58dMfDzC7pda61l1zrfkaefVPGfURHSvYjdWnkZIUctec9JlczS1ARbDeTVqg" +
            "/6KmZwtzwKdwUvMS6aVsIDlF9MRkU7qN0Ei/3xnr+vewRPKzdyyVLGlmvWB3hXnqkWifBph1GZWgkzfQvPB/sHZgg/rJM+/gGI1/" +
            "G9kBoCMi0JUm7JZQAnceR6EY3O/tC59Ps+qI6ySzHRL8x59ZjU3Ojqyp6+rwEUUJir1E8JI4jkAYIBbDr0kmRBCMZEIyyoJ2UaRq" +
            "q4ns1orYLLuuiIMK7t5t62OExeuWq0dw9pj4kDcADLWYNK5bRadR/GiQPsHDu+bifCHZ6D8YeoTmBx5IuEKe0kysn+P0FgEAAQA="
    }
}
