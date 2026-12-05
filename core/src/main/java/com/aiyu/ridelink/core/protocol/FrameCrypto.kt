package com.aiyu.ridelink.core.protocol

/**
 * One-byte XOR obfuscation some displays expect on every frame (PROTOCOL.md, "Frame obfuscation"): bytes
 * `2 .. size-2` are XORed with the model's key, so the start byte, the DID and the trailing `FF` stay plain and a
 * checksum in byte 18 is XORed too. Stock: BleEngine.writeCharacteristicToCentral with BluetoothUtil.encryptData
 * (U716, 0xEB) and encryptDataU577Premium / decryptDataForNtorqU577 (U577 premium, 0xEA). XOR is its own inverse,
 * so the same call encodes a frame to send and decodes a received one.
 */
object FrameCrypto {
    /** A copy of [frame] with its payload XORed with [key]; [frame] itself when [key] is null or the frame too short. */
    fun xor(frame: ByteArray, key: Int?): ByteArray {
        if (key == null || frame.size < 4) return frame
        val out = frame.copyOf()
        for (i in 2..frame.size - 2) out[i] = (out[i].toInt() xor key).toByte()
        return out
    }

    /** Raider key (N360EncryptDecryptDataUtils). */
    const val RAIDER_KEY = 0xED

    internal fun did(f: ByteArray) = if (f.size < 2) -1 else ((f[0].toInt() and 0xFF) shl 8) or (f[1].toInt() and 0xFF)
    private val NAV_DIDS = setOf(0x5A4E, 0x5B4F)
    internal val RAIDER_MUSIC_DIDS = setOf(0x5B62, 0x5B65, 0x5B60)

    /**
     * The bytes to write for a plain [frame]; the only place frames are transformed. Raider (N360DataSenderToCluster
     * writeData / writeMusicData): music always 0xED, the rest plain. writeData XORs only when
     * Utils.updateCheckSumEncryption is false, and it never is: the name's year letter defaults to 2022 and the
     * check is `>= 2022` (issue #81: a 2025 Raider named `TVS2020810` sends plain frames).
     */
    fun encode(model: ClusterModel, frame: ByteArray): ByteArray = when (model.family) {
        ClusterFamily.N360 -> if (did(frame) in RAIDER_MUSIC_DIDS) xor(frame, RAIDER_KEY) else frame
        // Navigation frames get the checksum first (TVSMMapActivity.writeDataForU368 / U399 / U400 / U449,
        // ApacheMobileToCluster.addChecksumWriteEncryptedData).
        ClusterFamily.APACHE, ClusterFamily.RONIN ->
            xor(if (did(frame) in NAV_DIDS && frame.size == ClusterProtocol.FRAME_SIZE) ClusterProtocol.checksummed(frame) else frame, model.txXor)
        else -> xor(frame, model.txXor)
    }

    /** The plain frame for bytes the display notified. */
    fun decode(model: ClusterModel, frame: ByteArray): ByteArray = when (model.family) {
        ClusterFamily.N360 -> frame
        else -> xor(frame, model.rxXor)
    }
}
