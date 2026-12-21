package com.neccit.ic705remote.data.model

enum class RadioModel(val displayName: String, val defaultCivAddress: Int) {
    IC_705("IC-705", 0xA4),
    IC_7300("IC-7300", 0x94),
    IC_7610("IC-7610", 0x98),
    IC_9700("IC-9700", 0xA2),
    IC_7850("IC-7850", 0x8E),
    IC_7851("IC-7851", 0x8E),
    IC_7700("IC-7700", 0x74),
    IC_7600("IC-7600", 0x7A),
    IC_7100("IC-7100", 0x88),
    IC_7200("IC-7200", 0x76),
    IC_7410("IC-7410", 0x80),
    IC_R8600("IC-R8600", 0x96),
    IC_R8500("IC-R8500", 0x4A),
    IC_910H("IC-910H", 0x60),
    IC_746PRO("IC-746PRO", 0x66),
    IC_756PROIII("IC-756PROIII", 0x6E),
}
