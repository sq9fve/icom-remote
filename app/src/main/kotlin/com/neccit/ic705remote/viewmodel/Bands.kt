package com.neccit.ic705remote.viewmodel

/** Amateur bands with generous edges, so the chip lights up anywhere near the band. */
enum class Band(val label: String, val rangeHz: LongRange, val defaultHz: Long) {
    M160("160m", 1_800_000L..2_000_000L, 1_900_000L),
    M80("80m", 3_500_000L..4_000_000L, 3_750_000L),
    M60("60m", 5_250_000L..5_450_000L, 5_357_000L),
    M40("40m", 7_000_000L..7_300_000L, 7_100_000L),
    M30("30m", 10_100_000L..10_150_000L, 10_125_000L),
    M20("20m", 14_000_000L..14_350_000L, 14_225_000L),
    M17("17m", 18_068_000L..18_168_000L, 18_130_000L),
    M15("15m", 21_000_000L..21_450_000L, 21_300_000L),
    M12("12m", 24_890_000L..24_990_000L, 24_940_000L),
    M10("10m", 28_000_000L..29_700_000L, 28_500_000L),
    M6("6m", 50_000_000L..54_000_000L, 50_125_000L),
    M2("2m", 144_000_000L..148_000_000L, 144_200_000L),
    CM70("70cm", 430_000_000L..450_000_000L, 432_100_000L);

    companion object {
        fun of(hz: Long): Band? = entries.firstOrNull { hz in it.rangeHz }
    }
}
