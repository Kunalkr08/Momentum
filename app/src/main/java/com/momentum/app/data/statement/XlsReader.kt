package com.momentum.app.data.statement

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reads the cell values of a legacy Excel 97–2003 (.xls, BIFF8) workbook, without a library.
 *
 * An .xls file is a compound file (a small FAT file system) holding a "Workbook" stream of BIFF
 * records. Only what a statement needs is read: sheet names, the shared string table, text,
 * number and formula-result cells, and which cell formats are dates.
 */
object XlsReader {
    fun read(bytes: ByteArray): List<StatementTable> {
        val stream = CompoundFile(bytes).stream("Workbook")
            ?: if (CompoundFile(bytes).stream("Book") != null) {
                throw StatementFormatException("This is a very old Excel file. Open it in Excel or Google Sheets and save it as .xlsx or .csv.")
            } else {
                throw StatementFormatException("This Excel file couldn't be read. Open it in Excel or Google Sheets and save it as .xlsx or .csv.")
            }
        return try {
            Biff(stream).read()
        } catch (exception: IndexOutOfBoundsException) {
            throw StatementFormatException("This Excel file couldn't be read. Open it in Excel or Google Sheets and save it as .xlsx or .csv.")
        } catch (exception: java.nio.BufferUnderflowException) {
            throw StatementFormatException("This Excel file couldn't be read. Open it in Excel or Google Sheets and save it as .xlsx or .csv.")
        }
    }

    /** The compound file (OLE2) container: sectors, the FAT, the mini stream and the directory. */
    private class CompoundFile(private val bytes: ByteArray) {
        private val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        private val sectorSize = 1 shl u16(0x1E)
        private val miniSectorSize = 1 shl u16(0x20)
        private val miniCutoff = u32(0x38)
        private val fat: IntArray = readFat()

        private fun u16(offset: Int) = buffer.getShort(offset).toInt() and 0xFFFF
        private fun u32(offset: Int) = buffer.getInt(offset)

        private fun sectorOffset(sector: Int) = (sector + 1).toLong() * sectorSize

        private fun readFat(): IntArray {
            if (sectorSize != 512 && sectorSize != 4096) throw StatementFormatException("This Excel file couldn't be read.")
            val fatSectors = mutableListOf<Int>()
            for (i in 0 until 109) {
                val sector = u32(0x4C + i * 4)
                if (sector >= 0) fatSectors += sector
            }
            var difat = u32(0x44)
            var guard = 0
            val perSector = sectorSize / 4
            while (difat >= 0 && guard++ < 10_000) {
                val base = sectorOffset(difat)
                if (base + sectorSize > bytes.size) break
                for (i in 0 until perSector - 1) {
                    val sector = buffer.getInt((base + i * 4).toInt())
                    if (sector >= 0) fatSectors += sector
                }
                difat = buffer.getInt((base + (perSector - 1) * 4).toInt())
            }
            val entries = IntArray(fatSectors.size * perSector)
            fatSectors.forEachIndexed { index, sector ->
                val base = sectorOffset(sector)
                for (i in 0 until perSector) {
                    val at = base + i * 4
                    entries[index * perSector + i] = if (at + 4 <= bytes.size) buffer.getInt(at.toInt()) else END_OF_CHAIN
                }
            }
            return entries
        }

        private fun chain(start: Int, next: IntArray): List<Int> {
            val sectors = mutableListOf<Int>()
            var sector = start
            while (sector >= 0 && sector < next.size && sectors.size <= next.size) {
                sectors += sector
                sector = next[sector]
            }
            return sectors
        }

        private fun readChain(start: Int, size: Long): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            for (sector in chain(start, fat)) {
                val offset = sectorOffset(sector)
                if (offset >= bytes.size) break
                out.write(bytes, offset.toInt(), minOf(sectorSize.toLong(), bytes.size - offset).toInt())
                if (out.size() >= size) break
            }
            return out.toByteArray().copyOf(minOf(size, out.size().toLong()).toInt())
        }

        private data class Entry(val name: String, val type: Int, val start: Int, val size: Long)

        private val entries: List<Entry> by lazy {
            val directory = readChain(u32(0x30), Long.MAX_VALUE)
            val dir = ByteBuffer.wrap(directory).order(ByteOrder.LITTLE_ENDIAN)
            (0 until directory.size / 128).map { i ->
                val base = i * 128
                val nameLength = (dir.getShort(base + 0x40).toInt() and 0xFFFF).coerceIn(0, 64)
                val name = String(directory, base, maxOf(0, nameLength - 2), Charsets.UTF_16LE)
                Entry(
                    name = name,
                    type = directory[base + 0x42].toInt(),
                    start = dir.getInt(base + 0x74),
                    size = dir.getInt(base + 0x78).toLong() and 0xFFFFFFFFL,
                )
            }
        }

        fun stream(name: String): ByteArray? {
            val entry = entries.firstOrNull { it.type == 2 && it.name.equals(name, ignoreCase = true) } ?: return null
            if (entry.size >= miniCutoff) return readChain(entry.start, entry.size)
            // Small streams live in the mini stream, stored in the root entry's chain.
            val root = entries.firstOrNull { it.type == 5 } ?: return null
            val miniStream = readChain(root.start, root.size)
            val miniFatBytes = readChain(u32(0x3C), Long.MAX_VALUE)
            val miniFat = ByteBuffer.wrap(miniFatBytes).order(ByteOrder.LITTLE_ENDIAN).let { b -> IntArray(miniFatBytes.size / 4) { b.getInt(it * 4) } }
            val out = java.io.ByteArrayOutputStream()
            for (sector in chain(entry.start, miniFat)) {
                val offset = sector * miniSectorSize
                if (offset >= miniStream.size) break
                out.write(miniStream, offset, minOf(miniSectorSize, miniStream.size - offset))
            }
            return out.toByteArray().copyOf(minOf(entry.size, out.size().toLong()).toInt())
        }

        companion object {
            const val END_OF_CHAIN = -2
        }
    }

    /** The BIFF8 records of the Workbook stream. */
    private class Biff(private val data: ByteArray) {
        private val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        private val strings = mutableListOf<String>()
        private val formats = mutableMapOf<Int, String>()
        private val xfFormats = mutableListOf<Int>()
        private var date1904 = false

        private class Record(val type: Int, val offset: Int, val length: Int)

        private fun recordAt(position: Int): Record? {
            if (position + 4 > data.size) return null
            val type = buffer.getShort(position).toInt() and 0xFFFF
            val length = buffer.getShort(position + 2).toInt() and 0xFFFF
            if (position + 4 + length > data.size) return null
            return Record(type, position + 4, length)
        }

        fun read(): List<StatementTable> {
            val sheets = mutableListOf<Pair<String, Int>>()
            var position = 0
            val first = recordAt(0)
            if (first == null || first.type != BOF || (buffer.getShort(first.offset).toInt() and 0xFFFF) != 0x0600) {
                throw StatementFormatException("This is a very old Excel file. Open it in Excel or Google Sheets and save it as .xlsx or .csv.")
            }
            // Workbook globals: up to the first EOF.
            while (true) {
                val record = recordAt(position) ?: break
                position = record.offset + record.length
                when (record.type) {
                    EOF -> break
                    BOUNDSHEET -> {
                        val sheetOffset = buffer.getInt(record.offset)
                        val kind = data[record.offset + 5].toInt()
                        val name = shortString(record.offset + 6)
                        if (kind == 0) sheets += name to sheetOffset
                    }
                    SST -> position = readSst(record)
                    FORMAT -> {
                        val id = buffer.getShort(record.offset).toInt() and 0xFFFF
                        formats[id] = unicodeString(record.offset + 2).first
                    }
                    XF -> xfFormats += buffer.getShort(record.offset + 2).toInt() and 0xFFFF
                    DATEMODE -> date1904 = buffer.getShort(record.offset).toInt() != 0
                }
            }
            val dateXfs = xfFormats.indices.filter { ExcelValues.isDateFormat(xfFormats[it], formats[xfFormats[it]]) }.toSet()
            return sheets.map { (name, offset) ->
                val rows = readSheet(offset, dateXfs)
                StatementTable(rows = rows, lines = rows.map { it.joinToString(", ") }, sheetName = name)
            }
        }

        private fun readSheet(start: Int, dateXfs: Set<Int>): List<List<String>> {
            val cells = sortedMapOf<Int, MutableMap<Int, String>>()
            fun put(row: Int, column: Int, value: String) {
                if (value.isNotBlank() && row in 0..200_000 && column in 0..200) cells.getOrPut(row) { mutableMapOf() }[column] = value.trim()
            }
            fun numberCell(row: Int, column: Int, xf: Int, value: Double) =
                put(row, column, if (xf in dateXfs) ExcelValues.date(value, date1904) ?: ExcelValues.number(value) else ExcelValues.number(value))

            var position = start
            var pendingString: Pair<Int, Int>? = null
            while (true) {
                val record = recordAt(position) ?: break
                position = record.offset + record.length
                val o = record.offset
                fun row() = buffer.getShort(o).toInt() and 0xFFFF
                fun col() = buffer.getShort(o + 2).toInt() and 0xFFFF
                fun xf() = buffer.getShort(o + 4).toInt() and 0xFFFF
                when (record.type) {
                    EOF -> break
                    LABELSST -> put(row(), col(), strings.getOrNull(buffer.getInt(o + 6)).orEmpty())
                    LABEL -> put(row(), col(), unicodeString(o + 6).first)
                    NUMBER -> numberCell(row(), col(), xf(), buffer.getDouble(o + 6))
                    RK -> numberCell(row(), col(), xf(), rk(buffer.getInt(o + 6)))
                    MULRK -> {
                        val first = col()
                        val count = (record.length - 6) / 6
                        for (i in 0 until count) {
                            val at = o + 4 + i * 6
                            numberCell(row(), first + i, buffer.getShort(at).toInt() and 0xFFFF, rk(buffer.getInt(at + 2)))
                        }
                    }
                    FORMULA -> {
                        // The cached result: a number, or a marker that a STRING record follows.
                        val special = (buffer.getShort(o + 12).toInt() and 0xFFFF) == 0xFFFF
                        if (!special) {
                            numberCell(row(), col(), xf(), buffer.getDouble(o + 6))
                        } else when (data[o + 6].toInt()) {
                            0 -> pendingString = row() to col()
                            1 -> put(row(), col(), if (data[o + 8].toInt() != 0) "TRUE" else "FALSE")
                        }
                    }
                    STRING -> pendingString?.let { (r, c) -> put(r, c, unicodeString(o).first) }.also { pendingString = null }
                }
            }
            val last = cells.keys.maxOrNull() ?: return emptyList()
            return (0..last).map { index ->
                val row = cells[index] ?: return@map emptyList()
                List((row.keys.maxOrNull() ?: -1) + 1) { row[it].orEmpty() }
            }
        }

        /** An RK number: a packed integer or the high half of a double, maybe times 100. */
        private fun rk(raw: Int): Double {
            val value = if (raw and 0x02 != 0) {
                (raw shr 2).toDouble()
            } else {
                java.lang.Double.longBitsToDouble((raw and 0xFFFFFFFC.toInt()).toLong() shl 32)
            }
            return if (raw and 0x01 != 0) value / 100 else value
        }

        /** ShortXLUnicodeString: 1-byte length, flags, characters. */
        private fun shortString(at: Int): String {
            val length = data[at].toInt() and 0xFF
            val wide = data[at + 1].toInt() and 0x01 != 0
            return chars(at + 2, length, wide)
        }

        /** XLUnicodeString: 2-byte length, flags, characters. Returns the text and the next offset. */
        private fun unicodeString(at: Int): Pair<String, Int> {
            val length = buffer.getShort(at).toInt() and 0xFFFF
            val wide = data[at + 2].toInt() and 0x01 != 0
            return chars(at + 3, length, wide) to at + 3 + length * (if (wide) 2 else 1)
        }

        private fun chars(at: Int, count: Int, wide: Boolean): String =
            if (wide) String(data, at, count * 2, Charsets.UTF_16LE) else String(data, at, count, Charsets.ISO_8859_1)

        /**
         * The shared string table, which runs on into CONTINUE records. A string's characters may
         * be split across records; the part in the next record starts with a fresh flags byte.
         */
        private fun readSst(sst: Record): Int {
            val segments = mutableListOf(sst.offset to sst.offset + sst.length)
            var position = sst.offset + sst.length
            while (true) {
                val next = recordAt(position) ?: break
                if (next.type != CONTINUE) break
                segments += next.offset to next.offset + next.length
                position = next.offset + next.length
            }
            val reader = SegmentReader(segments)
            reader.skip(4)
            val unique = reader.int()
            repeat(unique.coerceAtMost(1_000_000)) {
                if (!reader.hasMore()) return position
                val length = reader.u16()
                val flags = reader.u8()
                var wide = flags and 0x01 != 0
                val runs = if (flags and 0x08 != 0) reader.u16() else 0
                val extSize = if (flags and 0x04 != 0) reader.int() else 0
                val text = StringBuilder()
                var remaining = length
                while (remaining > 0) {
                    if (reader.atSegmentEnd()) {
                        reader.nextSegment()
                        wide = reader.u8() and 0x01 != 0
                    }
                    val available = reader.segmentRemaining() / (if (wide) 2 else 1)
                    val take = minOf(remaining, available)
                    if (take <= 0) { reader.nextSegment(); if (!reader.hasMore()) break; wide = reader.u8() and 0x01 != 0; continue }
                    text.append(chars(reader.position, take, wide))
                    reader.skip(take * (if (wide) 2 else 1))
                    remaining -= take
                }
                reader.skip(runs * 4 + extSize)
                strings += text.toString()
            }
            return position
        }

        /** Reads across the SST and its CONTINUE records as one byte run. */
        private inner class SegmentReader(private val segments: List<Pair<Int, Int>>) {
            private var index = 0
            var position = segments[0].first
                private set

            fun hasMore() = index < segments.size && (position < segments[index].second || index + 1 < segments.size)
            fun atSegmentEnd() = position >= segments[index].second && index + 1 < segments.size
            fun segmentRemaining() = segments[index].second - position
            fun nextSegment() {
                if (index + 1 < segments.size) {
                    index++
                    position = segments[index].first
                } else {
                    position = segments[index].second
                }
            }

            private fun ensure() {
                while (position >= segments[index].second && index + 1 < segments.size) nextSegment()
            }

            fun u8(): Int { ensure(); return data[position++].toInt() and 0xFF }
            fun u16(): Int = u8() or (u8() shl 8)
            fun int(): Int = u16() or (u16() shl 16)
            fun skip(count: Int) {
                var left = count
                while (left > 0) {
                    ensure()
                    val step = minOf(left, segments[index].second - position)
                    if (step <= 0) return
                    position += step
                    left -= step
                }
            }
        }

        companion object {
            const val BOF = 0x0809
            const val EOF = 0x000A
            const val BOUNDSHEET = 0x0085
            const val SST = 0x00FC
            const val CONTINUE = 0x003C
            const val FORMAT = 0x041E
            const val XF = 0x00E0
            const val DATEMODE = 0x0022
            const val LABELSST = 0x00FD
            const val LABEL = 0x0204
            const val NUMBER = 0x0203
            const val RK = 0x027E
            const val MULRK = 0x00BD
            const val FORMULA = 0x0006
            const val STRING = 0x0207
        }
    }
}
