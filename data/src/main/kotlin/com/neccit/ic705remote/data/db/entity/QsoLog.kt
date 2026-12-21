package com.neccit.ic705remote.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "qso_log")
data class QsoLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTimeMs: Long,
    val endTimeMs: Long = 0,
    val frequencyHz: Long,
    val mode: String,
    val callsign: String = "",
    val rstSent: String = "59",
    val rstReceived: String = "59",
    val operatorName: String = "",
    val grid: String = "",
    val comment: String = "",
    val profileId: Long = 0,
)
