package com.example.gridsurge.friends.util

/**
 * Pure-Kotlin ISO/IEC 18004 Byte-mode QR Code matrix generator (Versions 2 & 3, Error Correction L).
 * Zero external dependencies and zero camera permission overhead.
 */
object QrMatrixEncoder {

    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val totalCodewords: Int,
        val ecCodewords: Int,
        val alignmentCenters: IntArray
    ) {
        val dataCodewords: Int get() = totalCodewords - ecCodewords
    }

    private val VERSION_2 = VersionSpec(
        version = 2,
        size = 25,
        totalCodewords = 44,
        ecCodewords = 10,
        alignmentCenters = intArrayOf(6, 18)
    )

    private val VERSION_3 = VersionSpec(
        version = 3,
        size = 29,
        totalCodewords = 70,
        ecCodewords = 15,
        alignmentCenters = intArrayOf(6, 22)
    )

    // EC Level L (01) + Mask 0 (000): BCH-encoded 15-bit format sequence with XOR mask 0x5412
    private const val FORMAT_L_MASK0 = 0x77C4

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if ((x and 0x100) != 0) {
                x = x xor 0x11D
            }
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[GF_LOG[a] + GF_LOG[b]]
    }

    /**
     * Encodes UTF-8 payload (up to 53 bytes) into a square QR boolean matrix (`true` = dark module).
     */
    fun encode(payload: String): Array<BooleanArray> {
        val bytes = payload.toByteArray(Charsets.UTF_8)
        val spec = when {
            bytes.size <= 32 -> VERSION_2
            bytes.size <= 53 -> VERSION_3
            else -> throw IllegalArgumentException("Payload too long (${bytes.size} bytes; max 53)")
        }

        val data = buildDataCodewords(bytes, spec.dataCodewords)
        val ec = computeReedSolomonEc(data, spec.ecCodewords)
        val allCodewords = ByteArray(spec.totalCodewords)
        data.copyInto(allCodewords, destinationOffset = 0)
        ec.copyInto(allCodewords, destinationOffset = data.size)

        val size = spec.size
        val matrix = Array(size) { BooleanArray(size) }
        val reserved = Array(size) { BooleanArray(size) }

        placeFinderPatterns(matrix, reserved, size)
        placeAlignmentPatterns(matrix, reserved, spec.alignmentCenters)
        placeTimingPatterns(matrix, reserved, size)
        reserveFormatAndDarkModule(matrix, reserved, size, spec.version)
        placeDataBitsWithMask0(matrix, reserved, size, allCodewords)
        writeFormatBits(matrix, size, FORMAT_L_MASK0)

        return matrix
    }

    private fun buildDataCodewords(payload: ByteArray, capacity: Int): ByteArray {
        val bits = ArrayList<Int>(capacity * 8)
        fun appendBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) {
                bits.add((value ushr i) and 1)
            }
        }

        // Byte mode indicator (0100) + 8-bit char count
        appendBits(0b0100, 4)
        appendBits(payload.size, 8)
        for (b in payload) {
            appendBits(b.toInt() and 0xFF, 8)
        }

        // Up to 4 terminator zero bits
        val maxBits = capacity * 8
        val terminator = minOf(4, maxBits - bits.size)
        repeat(terminator) { bits.add(0) }

        // Pad to byte boundary
        while (bits.size % 8 != 0) bits.add(0)

        val out = ByteArray(capacity)
        val byteLen = bits.size / 8
        for (i in 0 until byteLen) {
            var v = 0
            for (b in 0 until 8) {
                v = (v shl 1) or bits[i * 8 + b]
            }
            out[i] = v.toByte()
        }

        // Alternating 0xEC / 0x11 pad bytes
        var padIdx = byteLen
        var toggle = true
        while (padIdx < capacity) {
            out[padIdx++] = (if (toggle) 0xEC else 0x11).toByte()
            toggle = !toggle
        }
        return out
    }

    private fun computeReedSolomonEc(data: ByteArray, ecCount: Int): ByteArray {
        var gen = intArrayOf(1)
        for (i in 0 until ecCount) {
            val next = IntArray(gen.size + 1)
            val factor = GF_EXP[i]
            for (j in gen.indices) {
                next[j] = next[j] xor gen[j]
                next[j + 1] = next[j + 1] xor gfMul(gen[j], factor)
            }
            gen = next
        }

        val work = IntArray(data.size + ecCount)
        for (i in data.indices) {
            work[i] = data[i].toInt() and 0xFF
        }
        for (i in data.indices) {
            val coef = work[i]
            if (coef != 0) {
                for (j in gen.indices) {
                    work[i + j] = work[i + j] xor gfMul(gen[j], coef)
                }
            }
        }
        return ByteArray(ecCount) { idx -> work[data.size + idx].toByte() }
    }

    private fun placeFinderPatterns(matrix: Array<BooleanArray>, reserved: Array<BooleanArray>, size: Int) {
        val origins = arrayOf(0 to 0, 0 to (size - 7), (size - 7) to 0)
        for ((r0, c0) in origins) {
            for (dr in -1..7) {
                for (dc in -1..7) {
                    val r = r0 + dr
                    val c = c0 + dc
                    if (r !in 0 until size || c !in 0 until size) continue
                    reserved[r][c] = true
                    val isDark = if (dr in 0..6 && dc in 0..6) {
                        dr == 0 || dr == 6 || dc == 0 || dc == 6 || (dr in 2..4 && dc in 2..4)
                    } else {
                        false
                    }
                    matrix[r][c] = isDark
                }
            }
        }
    }

    private fun placeAlignmentPatterns(matrix: Array<BooleanArray>, reserved: Array<BooleanArray>, centers: IntArray) {
        for (rCenter in centers) {
            for (cCenter in centers) {
                if (reserved[rCenter][cCenter]) continue
                for (dr in -2..2) {
                    for (dc in -2..2) {
                        val r = rCenter + dr
                        val c = cCenter + dc
                        reserved[r][c] = true
                        matrix[r][c] = (kotlin.math.abs(dr) == 2 || kotlin.math.abs(dc) == 2 || (dr == 0 && dc == 0))
                    }
                }
            }
        }
    }

    private fun placeTimingPatterns(matrix: Array<BooleanArray>, reserved: Array<BooleanArray>, size: Int) {
        for (i in 8 until size - 8) {
            val dark = (i % 2 == 0)
            if (!reserved[6][i]) {
                reserved[6][i] = true
                matrix[6][i] = dark
            }
            if (!reserved[i][6]) {
                reserved[i][6] = true
                matrix[i][6] = dark
            }
        }
    }

    private fun reserveFormatAndDarkModule(
        matrix: Array<BooleanArray>,
        reserved: Array<BooleanArray>,
        size: Int,
        version: Int
    ) {
        // Reserve top-left format strip
        for (i in 0..8) {
            if (!reserved[8][i]) reserved[8][i] = true
            if (!reserved[i][8]) reserved[i][8] = true
        }
        // Reserve top-right and bottom-left format strips
        for (i in size - 8 until size) {
            reserved[8][i] = true
        }
        for (i in size - 7 until size) {
            reserved[i][8] = true
        }
        // Mandatory dark module
        val darkRow = 4 * version + 9
        reserved[darkRow][8] = true
        matrix[darkRow][8] = true
    }

    private fun placeDataBitsWithMask0(
        matrix: Array<BooleanArray>,
        reserved: Array<BooleanArray>,
        size: Int,
        codewords: ByteArray
    ) {
        val totalBits = codewords.size * 8
        var bitIndex = 0
        var col = size - 1
        var upward = true

        while (col > 0) {
            if (col == 6) col-- // Skip vertical timing column
            for (step in 0 until size) {
                val r = if (upward) size - 1 - step else step
                for (dc in 0..1) {
                    val c = col - dc
                    if (!reserved[r][c]) {
                        val rawBit = if (bitIndex < totalBits) {
                            val byteVal = codewords[bitIndex ushr 3].toInt() and 0xFF
                            ((byteVal ushr (7 - (bitIndex and 7))) and 1) == 1
                        } else {
                            false
                        }
                        bitIndex++
                        // Mask pattern 0: (r + c) % 2 == 0
                        matrix[r][c] = rawBit xor (((r + c) and 1) == 0)
                    }
                }
            }
            col -= 2
            upward = !upward
        }
    }

    private fun writeFormatBits(matrix: Array<BooleanArray>, size: Int, formatBits: Int) {
        for (i in 0..14) {
            val bit = ((formatBits ushr i) and 1) == 1
            // Vertical strip (col 8 + bottom-left)
            val r = when {
                i < 6 -> i
                i < 8 -> i + 1
                else -> size - 15 + i
            }
            matrix[r][8] = bit

            // Horizontal strip (row 8 right-to-left)
            val c = when {
                i < 8 -> size - 1 - i
                i < 9 -> 15 - i
                else -> 14 - i
            }
            matrix[8][c] = bit
        }
    }
}
