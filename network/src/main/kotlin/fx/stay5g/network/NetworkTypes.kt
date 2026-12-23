package fx.stay5g.network

/**
 * The network types a SIM may use. Android prints them as names but only accepts them as a binary number,
 * so restoring a setting exactly depends on knowing every name.
 */
@JvmInline
value class NetworkTypes(val mask: Long) {
    val isFiveGOnly get() = mask == FiveGOnly.mask

    val allows5g get() = mask and FiveGOnly.mask != 0L

    fun with5g() = NetworkTypes(mask or FiveGOnly.mask)

    fun toBinary(): String = mask.toString(2)

    companion object {
        /** In Android's order: type n is bit n - 1. */
        private val names = listOf(
            "GPRS", "EDGE", "UMTS", "CDMA", "CDMA - EvDo rev. 0", "CDMA - EvDo rev. A", "CDMA - 1xRTT",
            "HSDPA", "HSUPA", "HSPA", "iDEN", "CDMA - EvDo rev. B", "LTE", "CDMA - eHRPD", "HSPA+",
            "GSM", "TD_SCDMA", "IWLAN", "LTE_CA", "NR",
        )
        private val failedRead = (1L shl names.size) - 1

        val FiveGOnly = NetworkTypes(1L shl names.indexOf("NR"))

        val FiveGAnd4g = NetworkTypes(FiveGOnly.mask or (1L shl names.indexOf("LTE")) or (1L shl names.indexOf("LTE_CA")))

        /** Every type a phone normally allows. iDEN is dead and IWLAN isn't a mobile network. */
        val Everything = NetworkTypes(failedRead and (1L shl names.indexOf("iDEN")).inv() and (1L shl names.indexOf("IWLAN")).inv())

        /** Null unless every name is known, because a partly understood setting can't be restored. */
        fun parse(output: String): NetworkTypes? {
            val mask = output.trim().split("|").fold(0L) { mask, name ->
                val bit = names.indexOf(name)
                if (bit < 0) return null
                mask or (1L shl bit)
            }
            // Android prints -1, its error value, as all twenty names.
            return NetworkTypes(mask).takeUnless { mask == failedRead }
        }
    }
}
