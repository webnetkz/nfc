package com.appswebnetkz.domofon.nfc

import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import com.appswebnetkz.domofon.data.TagRepository

class NfcCardEmulationService : HostApduService() {
    private val repository by lazy { TagRepository(this) }

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray {
        if (commandApdu == null || commandApdu.isEmpty()) {
            return STATUS_FAILED
        }

        return if (isSelectAidApdu(commandApdu)) {
            STATUS_SUCCESS
        } else {
            val activeTag = repository.getActiveTag() ?: return STATUS_NO_ACTIVE_TAG
            val tagBytes = activeTag.uidHex.hexToByteArray() ?: return STATUS_FAILED
            tagBytes + STATUS_SUCCESS
        }
    }

    override fun onDeactivated(reason: Int) = Unit

    private fun isSelectAidApdu(apdu: ByteArray): Boolean {
        if (apdu.size < 5) return false
        val headerMatches = apdu
            .copyOfRange(0, SELECT_APDU_HEADER.size)
            .contentEquals(SELECT_APDU_HEADER)
        if (!headerMatches) return false

        val lc = apdu[4].toInt() and 0xFF
        val expectedLength = 5 + lc
        if (apdu.size < expectedLength) return false

        val aid = apdu.copyOfRange(5, expectedLength)
        return aid.contentEquals(AID)
    }

    private fun String.hexToByteArray(): ByteArray? {
        val normalized = trim().replace(" ", "")
        if (normalized.length % 2 != 0) return null

        return runCatching {
            ByteArray(normalized.length / 2) { index ->
                val start = index * 2
                normalized.substring(start, start + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }

    private companion object {
        private val SELECT_APDU_HEADER = byteArrayOf(
            0x00.toByte(),
            0xA4.toByte(),
            0x04.toByte(),
            0x00.toByte()
        )
        private val AID = byteArrayOf(
            0xF0.toByte(),
            0x01.toByte(),
            0x02.toByte(),
            0x03.toByte(),
            0x04.toByte(),
            0x05.toByte(),
            0x06.toByte()
        )

        private val STATUS_SUCCESS = byteArrayOf(0x90.toByte(), 0x00.toByte())
        private val STATUS_FAILED = byteArrayOf(0x6F.toByte(), 0x00.toByte())
        private val STATUS_NO_ACTIVE_TAG = byteArrayOf(0x6A.toByte(), 0x82.toByte())
    }
}
