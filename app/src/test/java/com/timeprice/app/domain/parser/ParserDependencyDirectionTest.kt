package com.timeprice.app.domain.parser

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards the outer-layer dependency direction for the pure parser domain package. */
class ParserDependencyDirectionTest {
    private val outerRecognitionReference = Regex(
        """(?<![A-Za-z0-9_])com\s*\.\s*timeprice\s*\.\s*app\s*\.\s*recognition(?![A-Za-z0-9_])"""
    )

    @Test
    fun parserSourcesDoNotReferenceOuterRecognitionPackage() {
        val files = parserSourceDir().walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.relativeTo(parserSourceDir()).invariantSeparatorsPath }
            .toList()
        assertTrue("Parser source scan unexpectedly found no Kotlin files", files.isNotEmpty())
        assertTrue("Parser source scan did not include PriceParser.kt", files.any { it.name == "PriceParser.kt" })

        val violations = files.flatMap { file ->
            val code = maskCommentsAndLiterals(file.readText())
            outerRecognitionReference.findAll(code).map { match ->
                val line = code.substring(0, match.range.first).count { it == '\n' } + 1
                file.name + ":" + line
            }.toList()
        }
        assertTrue(
            "domain.parser must not import or fully qualify com.timeprice.app.recognition: " + violations.joinToString(),
            violations.isEmpty()
        )
    }

    @Test
    fun ocrTextTypesStayOwnedByPureParserDomain() {
        assertEquals("com.timeprice.app.domain.parser", OcrLine::class.java.packageName)
        assertEquals("com.timeprice.app.domain.parser", SymbolBox::class.java.packageName)

        val line = OcrLine("到手价：¥680", Bounds(10, 20, 110, 80), listOf(SymbolBox("¥680", Bounds(50, 20, 110, 80))))
        assertEquals(Bounds(10, 20, 110, 80), line.bounds)
        assertEquals(Bounds(50, 20, 110, 80), line.symbols.single().bounds)
    }

    @Test
    fun dependencyScannerDetectsCodeReferencesWithoutMatchingCommentsOrStrings() {
        val ignored = """
            // import com.timeprice.app.recognition.OcrLine
            /* com.timeprice.app.recognition.OcrLine */
            val text = "com.timeprice.app.recognition.OcrLine"
        """.trimIndent()
        assertTrue(findOuterRecognitionReferences(ignored).isEmpty())

        val imported = "import com.timeprice.app.recognition.OcrLine"
        val qualified = "val line: com.timeprice.app.recognition.OcrLine? = null"
        assertEquals(listOf(1), findOuterRecognitionReferences(imported))
        assertEquals(listOf(1), findOuterRecognitionReferences(qualified))
    }

    private fun findOuterRecognitionReferences(source: String): List<Int> {
        val code = maskCommentsAndLiterals(source)
        return outerRecognitionReference.findAll(code).map {
            code.substring(0, it.range.first).count { char -> char == '\n' } + 1
        }.toList()
    }

    private fun parserSourceDir(): File {
        val relative = "src/main/java/com/timeprice/app/domain/parser"
        val cwd = File(System.getProperty("user.dir") ?: ".").absoluteFile
        return generateSequence(cwd) { it.parentFile }
            .flatMap { directory -> sequenceOf(directory.resolve(relative), directory.resolve("app").resolve(relative)) }
            .firstOrNull { it.isDirectory }
            ?: error("Could not locate parser sources from " + cwd)
    }

    /**
     * Removes comments and string/char literal contents while preserving line
     * numbers. Dotted package references in executable Kotlin remain visible.
     */
    private fun maskCommentsAndLiterals(source: String): String {
        val masked = StringBuilder(source.length)
        var index = 0

        fun appendMasked(char: Char) {
            masked.append(if (char == '\n' || char == '\r') char else ' ')
        }

        while (index < source.length) {
            when {
                source.startsWith("//", index) -> {
                    while (index < source.length && source[index] != '\n') {
                        appendMasked(source[index])
                        index += 1
                    }
                }

                source.startsWith("/*", index) -> {
                    var depth = 1
                    masked.append("  ")
                    index += 2
                    while (index < source.length && depth > 0) {
                        when {
                            source.startsWith("/*", index) -> {
                                depth += 1
                                masked.append("  ")
                                index += 2
                            }

                            source.startsWith("*/", index) -> {
                                depth -= 1
                                masked.append("  ")
                                index += 2
                            }

                            else -> {
                                appendMasked(source[index])
                                index += 1
                            }
                        }
                    }
                }

                source.startsWith("\"\"\"", index) -> {
                    masked.append("   ")
                    index += 3
                    while (index < source.length && !source.startsWith("\"\"\"", index)) {
                        appendMasked(source[index])
                        index += 1
                    }
                    if (index < source.length) {
                        masked.append("   ")
                        index += 3
                    }
                }

                source[index] == '"' -> {
                    masked.append(' ')
                    index += 1
                    while (index < source.length) {
                        val char = source[index]
                        when {
                            char == '\\' && index + 1 < source.length -> {
                                appendMasked(char)
                                appendMasked(source[index + 1])
                                index += 2
                            }

                            char == '"' -> {
                                masked.append(' ')
                                index += 1
                                break
                            }

                            else -> {
                                appendMasked(char)
                                index += 1
                            }
                        }
                    }
                }

                source[index] == '\'' -> {
                    masked.append(' ')
                    index += 1
                    while (index < source.length) {
                        val char = source[index]
                        when {
                            char == '\\' && index + 1 < source.length -> {
                                appendMasked(char)
                                appendMasked(source[index + 1])
                                index += 2
                            }

                            char == '\'' -> {
                                masked.append(' ')
                                index += 1
                                break
                            }

                            else -> {
                                appendMasked(char)
                                index += 1
                            }
                        }
                    }
                }

                else -> {
                    masked.append(source[index])
                    index += 1
                }
            }
        }
        return masked.toString()
    }
}
