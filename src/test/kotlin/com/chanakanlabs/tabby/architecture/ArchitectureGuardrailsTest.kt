package com.chanakanlabs.tabby.architecture

import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.extension
import kotlin.io.path.isRegularFile

/**
 * Architectural guardrails enforced at test time.
 *
 * Each rule here locks in a real invariant that was violated in past bugs.
 * Adding a new rule is cheap. Removing one requires consensus in AGENTS.md.
 *
 * Rules:
 *  1. Jackson 3.x only — no `com.fasterxml.jackson.*` imports (Spring 4 boot).
 *  2. Money fields on entities must be `BigDecimal`, never Double/Float.
 *  3. REST controllers must not return `Map<String, Any>` / raw JSON shapes.
 *  4. Sync payloads must go through parsing helpers — no `BigDecimal(<string>)`
 *     in `SyncService` (parseDecimal / parseRequiredDecimal exist for a reason).
 *  5. Services must not echo raw exception messages to clients. Specifically:
 *     `ForbiddenException("...${'$'}{e.message}...")` or interpolating upstream
 *     error strings directly into client-facing messages is banned.
 */
class ArchitectureGuardrailsTest {

    private val projectRoot: Path = locateProjectRoot()
    private val mainSources: Path = projectRoot.resolve("src/main/kotlin")

    private fun locateProjectRoot(): Path {
        var candidate: Path = Paths.get("").toAbsolutePath()
        repeat(5) {
            if (Files.isDirectory(candidate.resolve("src/main/kotlin"))) return candidate
            candidate = candidate.parent ?: return candidate
        }
        return Paths.get("").toAbsolutePath()
    }

    private fun allKotlinSources(): List<Path> {
        if (!Files.isDirectory(mainSources)) return emptyList()
        return Files.walk(mainSources).use { stream ->
            stream.filter { it.isRegularFile() && it.extension == "kt" }.toList()
        }
    }

    private fun readLines(path: Path): List<IndexedValue<String>> {
        return Files.readAllLines(path).withIndex().toList()
    }

    private fun relativePath(path: Path): String = projectRoot.relativize(path).toString()

    // ─────────────────────────────────────────────────────────────────────────
    // Rule 1: Jackson 3.x only.
    // ─────────────────────────────────────────────────────────────────────────
    @TestFactory
    fun `no Jackson 2 (com_fasterxml_jackson) imports`(): List<DynamicTest> {
        val forbidden = Regex("""^\s*import\s+com\.fasterxml\.jackson\.""")
        return listOf(
            dynamicTest("all main sources use tools.jackson (Jackson 3.x)") {
                val violations = allKotlinSources().flatMap { path ->
                    readLines(path).filter { forbidden.containsMatchIn(it.value) }.map { (lineIdx, line) ->
                        "${relativePath(path)}:${lineIdx + 1}  ${line.trim()}"
                    }
                }
                if (violations.isNotEmpty()) {
                    fail<Unit>(
                        "Project uses Jackson 3.x (`tools.jackson.*`). Replace these imports:\n" +
                            violations.joinToString("\n")
                    )
                }
            },
        )
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Rule 2: Money fields on entities must be BigDecimal.
    // ─────────────────────────────────────────────────────────────────────────
    @TestFactory
    fun `entity money fields are BigDecimal`(): List<DynamicTest> {
        val moneyFieldNames = listOf(
            "amount",
            "price",
            "totalBill",
            "taxAmount",
            "serviceChargeAmount",
            "discountAmount",
            "subtotal",
            "balance",
        )
        val entityDir = mainSources.resolve("com/chanakanlabs/tabby/entity")
        val forbiddenTypes = Regex("""\b(Double|Float)\b""")
        return listOf(
            dynamicTest("no Double/Float fields on entity money properties") {
                if (!Files.isDirectory(entityDir)) return@dynamicTest
                val violations = mutableListOf<String>()
                Files.walk(entityDir).use { stream ->
                    stream.filter { it.isRegularFile() && it.extension == "kt" }.forEach { path ->
                        readLines(path).forEach { (lineIdx, line) ->
                            val stripped = line.trim()
                            if (!stripped.startsWith("var ") && !stripped.startsWith("val ")) return@forEach
                            val matchesMoneyName = moneyFieldNames.any { name ->
                                Regex("""\b(var|val)\s+$name\b""").containsMatchIn(stripped)
                            }
                            if (matchesMoneyName && forbiddenTypes.containsMatchIn(stripped)) {
                                violations += "${relativePath(path)}:${lineIdx + 1}  $stripped"
                            }
                        }
                    }
                }
                if (violations.isNotEmpty()) {
                    fail<Unit>(
                        "Money fields must use BigDecimal (never Double/Float):\n" +
                            violations.joinToString("\n")
                    )
                }
            },
        )
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Rule 3: Controllers must not return Map<String, Any>.
    // ─────────────────────────────────────────────────────────────────────────
    @TestFactory
    fun `REST controllers return typed DTOs not Map`(): List<DynamicTest> {
        val controllerDir = mainSources.resolve("com/chanakanlabs/tabby/controller")
        // `Map<String, Any` or `Map<String, Any?` — allow the ErrorResponse DTO pattern but ban untyped maps.
        val forbidden = Regex("""Map<\s*String\s*,\s*Any\??\s*>""")
        return listOf(
            dynamicTest("no Map<String, Any> in controller files") {
                if (!Files.isDirectory(controllerDir)) return@dynamicTest
                val violations = mutableListOf<String>()
                Files.walk(controllerDir).use { stream ->
                    stream.filter { it.isRegularFile() && it.extension == "kt" }.forEach { path ->
                        readLines(path).forEach { (lineIdx, line) ->
                            if (forbidden.containsMatchIn(line)) {
                                violations += "${relativePath(path)}:${lineIdx + 1}  ${line.trim()}"
                            }
                        }
                    }
                }
                if (violations.isNotEmpty()) {
                    fail<Unit>(
                        "Controllers must return typed DTOs, not `Map<String, Any>`:\n" +
                            violations.joinToString("\n")
                    )
                }
            },
        )
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Rule 4: SyncService must not call BigDecimal(str) directly — every money
    // string goes through parseDecimal / parseRequiredDecimal for validation.
    // ─────────────────────────────────────────────────────────────────────────
    @TestFactory
    fun `SyncService parses money via helpers only`(): List<DynamicTest> {
        val syncPath = mainSources.resolve("com/chanakanlabs/tabby/service/SyncService.kt")
        // Matches `BigDecimal(` but NOT `BigDecimal.` / `BigDecimal::`.
        val rawBigDecimal = Regex("""\bBigDecimal\s*\(""")
        return listOf(
            dynamicTest("no raw BigDecimal(str) calls in SyncService") {
                if (!Files.isRegularFile(syncPath)) return@dynamicTest
                val violations = readLines(syncPath).filter { (_, line) ->
                    val stripped = line.trim()
                    // Allow the helper implementations themselves and the ZERO fallback.
                    if (stripped.startsWith("//")) return@filter false
                    if (stripped.contains("BigDecimal.ZERO")) return@filter false
                    rawBigDecimal.containsMatchIn(stripped)
                }.map { (lineIdx, line) -> "SyncService.kt:${lineIdx + 1}  ${line.trim()}" }

                // Filter out the two legitimate uses inside the helpers.
                val offending = violations.filterNot {
                    it.contains("return BigDecimal(trimmed)") ||
                        it.contains("BigDecimal(trimmed)")
                }
                if (offending.isNotEmpty()) {
                    fail<Unit>(
                        "SyncService must parse money through parseDecimal/parseRequiredDecimal:\n" +
                            offending.joinToString("\n")
                    )
                }
            },
        )
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Rule 5: Services must not interpolate upstream exception text into
    // client-facing messages. Catches patterns like:
    //   throw ForbiddenException("... ${'$'}{e.message} ...")
    //   throw ForbiddenException("... ${'$'}{verificationResult.message}")
    // ─────────────────────────────────────────────────────────────────────────
    @TestFactory
    fun `client-facing exceptions do not leak upstream details`(): List<DynamicTest> {
        val serviceDir = mainSources.resolve("com/chanakanlabs/tabby/service")
        val leakyThrow = Regex("""throw\s+(Forbidden|NotFound|Conflict|Unauthorized|BadRequest)Exception\s*\(\s*"[^"]*\$\{\s*([a-zA-Z_][a-zA-Z0-9_.]*)\s*\.(message|getMessage\(\))""")
        val leakyInterpolation = Regex("""throw\s+(Forbidden|NotFound|Conflict|Unauthorized|BadRequest)Exception\s*\(\s*"[^"]*\$\{[^}]*(verificationResult|upstream|rdcwResponse|slipResult)[^}]*\}""")

        return listOf(
            dynamicTest("no exception-message leaks through thrown client exceptions") {
                if (!Files.isDirectory(serviceDir)) return@dynamicTest
                val violations = mutableListOf<String>()
                Files.walk(serviceDir).use { stream ->
                    stream.filter { it.isRegularFile() && it.extension == "kt" }.forEach { path ->
                        readLines(path).forEach { (lineIdx, line) ->
                            val stripped = line.trim()
                            if (stripped.startsWith("//")) return@forEach
                            if (leakyThrow.containsMatchIn(stripped) ||
                                leakyInterpolation.containsMatchIn(stripped)
                            ) {
                                violations += "${relativePath(path)}:${lineIdx + 1}  $stripped"
                            }
                        }
                    }
                }
                if (violations.isNotEmpty()) {
                    fail<Unit>(
                        "Client-facing exceptions must not embed upstream error messages. " +
                            "Log the detail server-side, throw a generic message:\n" +
                            violations.joinToString("\n")
                    )
                }
            },
        )
    }
}
