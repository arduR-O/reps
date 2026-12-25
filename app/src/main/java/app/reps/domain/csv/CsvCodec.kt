package app.reps.domain.csv

/**
 * Parse and encode strict RFC-4180 CSV documents.
 *
 * Supports UTF-8 BOM stripping, quoted commas, multi-line quoted comments,
 * escaped double-quotes (`""`), trailing commas, and surrogate-pair emojis.
 */
object CsvCodec {
    /** Parse an RFC-4180 CSV text payload into rows of field strings. */
    fun parse(csvText: String): List<List<String>> {
        if (csvText.isEmpty()) return emptyList()
        val input = if (csvText.startsWith("\uFEFF")) csvText.substring(1) else csvText
        if (input.isEmpty()) return emptyList()

        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()

        var i = 0
        var inQuotes = false
        var fieldWasQuoted = false

        while (i < input.length) {
            val c = input[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < input.length && input[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                        i++
                        continue
                    }
                } else {
                    field.append(c)
                    i++
                }
            } else {
                when (c) {
                    '"' -> {
                        if (field.isEmpty()) {
                            inQuotes = true
                            fieldWasQuoted = true
                            i++
                        } else {
                            field.append(c)
                            i++
                        }
                    }
                    ',' -> {
                        currentRow += field.toString()
                        field.setLength(0)
                        fieldWasQuoted = false
                        i++
                    }
                    '\r' -> {
                        currentRow += field.toString()
                        field.setLength(0)
                        fieldWasQuoted = false
                        rows += currentRow
                        currentRow = mutableListOf()
                        if (i + 1 < input.length && input[i + 1] == '\n') {
                            i += 2
                        } else {
                            i++
                        }
                    }
                    '\n' -> {
                        currentRow += field.toString()
                        field.setLength(0)
                        fieldWasQuoted = false
                        rows += currentRow
                        currentRow = mutableListOf()
                        i++
                    }
                    else -> {
                        field.append(c)
                        i++
                    }
                }
            }
        }

        if (field.isNotEmpty() || fieldWasQuoted || currentRow.isNotEmpty()) {
            currentRow += field.toString()
            rows += currentRow
        }

        return rows.filter { row -> !(row.size == 1 && row[0].isEmpty()) }
    }

    /** Encode rows as RFC-4180 CSV, quoting columns in [alwaysQuoteColumnIndices]. */
    fun write(
        rows: List<List<String>>,
        alwaysQuoteColumnIndices: Set<Int> = emptySet(),
    ): String {
        val out = StringBuilder()
        rows.forEachIndexed { rowIndex, row ->
            row.forEachIndexed { colIndex, cell ->
                if (colIndex > 0) out.append(',')
                val forceQuote = rowIndex > 0 && colIndex in alwaysQuoteColumnIndices
                val needsQuote = forceQuote ||
                    cell.contains(',') ||
                    cell.contains('"') ||
                    cell.contains('\n') ||
                    cell.contains('\r')
                if (needsQuote) {
                    out.append('"')
                    for (ch in cell) {
                        if (ch == '"') out.append("\"\"") else out.append(ch)
                    }
                    out.append('"')
                } else {
                    out.append(cell)
                }
            }
            if (rowIndex < rows.lastIndex) {
                out.append('\n')
            }
        }
        return out.toString()
    }
}
