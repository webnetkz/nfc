package com.appswebnetkz.domofon.data

data class SavedTag(
    val id: String,
    val name: String,
    val uidHex: String,
    val keyType: String,
    val scannedAt: Long
)
