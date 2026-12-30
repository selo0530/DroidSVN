package com.droidsvn.app.core.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeHighlighterTest {

    @Test
    fun detectLanguage_mapsCommonFilenamesAndExtensions() {
        assertEquals(CodeLanguage.KOTLIN, CodeHighlighter.detectLanguage("src/MainActivity.kt"))
        assertEquals(CodeLanguage.CPP, CodeHighlighter.detectLanguage("server/packet_handler.cpp"))
        assertEquals(CodeLanguage.CPP, CodeHighlighter.detectLanguage("include/session.hpp"))
        assertEquals(CodeLanguage.XML, CodeHighlighter.detectLanguage("AndroidManifest.xml"))
        assertEquals(CodeLanguage.JSON, CodeHighlighter.detectLanguage("version.json"))
        assertEquals(CodeLanguage.PYTHON, CodeHighlighter.detectLanguage("scripts/deploy.py"))
        assertEquals(CodeLanguage.SHELL, CodeHighlighter.detectLanguage("Makefile"))
        assertEquals(CodeLanguage.SHELL, CodeHighlighter.detectLanguage("Dockerfile"))
        assertEquals(CodeLanguage.PROPERTIES, CodeHighlighter.detectLanguage("gradle.properties"))
        assertEquals(CodeLanguage.MARKDOWN, CodeHighlighter.detectLanguage("README.md"))
        assertEquals(CodeLanguage.PLAIN, CodeHighlighter.detectLanguage("notes.unknownext"))
    }

    @Test
    fun semanticHighlighting_detectsDeclaredTypesFunctionsConstantsAndParameters() {
        val kotlinCode = """
            // User session manager
            const val MAX_RETRY = 3
            data class session_record(val token: String)
            fun processPacket(payload: String): session_record {
                if (payload.isEmpty()) return session_record("")
                return session_record(payload)
            }
        """.trimIndent()

        val symbols = CodeHighlighter.extractSemanticSymbols(kotlinCode, CodeLanguage.KOTLIN)
        assertTrue("session_record" in symbols.types)
        assertTrue("processPacket" in symbols.functions)
        assertTrue("MAX_RETRY" in symbols.constants)
        assertTrue("payload" in symbols.parameters)

        val spans = CodeHighlighter.analyze(kotlinCode, CodeLanguage.KOTLIN)
        assertTrue(spans.any { it.type == HighlightTokenType.COMMENT })
        assertTrue(spans.any { it.type == HighlightTokenType.CONTROL_KEYWORD && kotlinCode.substring(it.start, it.end) == "if" })
        assertTrue(spans.any { it.type == HighlightTokenType.SEMANTIC_CONSTANT && kotlinCode.substring(it.start, it.end) == "MAX_RETRY" })
        assertTrue(spans.any { it.type == HighlightTokenType.SEMANTIC_TYPE && kotlinCode.substring(it.start, it.end) == "session_record" })
        assertTrue(spans.any { it.type == HighlightTokenType.SEMANTIC_FUNCTION && kotlinCode.substring(it.start, it.end) == "processPacket" })
        assertTrue(spans.any { it.type == HighlightTokenType.SEMANTIC_PARAMETER && kotlinCode.substring(it.start, it.end) == "payload" })
    }

    @Test
    fun cppAndJsonAndXmlHighlighting_producesExpectedTokenTypes() {
        val cppCode = """
            #include <vector>
            #define BUFFER_SIZE 1024
            typedef unsigned long packet_id_t;
            packet_id_t next_id() { return BUFFER_SIZE; }
        """.trimIndent()
        val cppSpans = CodeHighlighter.analyze(cppCode, CodeLanguage.CPP)
        assertTrue(cppSpans.any { it.type == HighlightTokenType.ANNOTATION && cppCode.substring(it.start, it.end) == "#include" })
        assertTrue(cppSpans.any { it.type == HighlightTokenType.SEMANTIC_CONSTANT && cppCode.substring(it.start, it.end) == "BUFFER_SIZE" })
        assertTrue(cppSpans.any { it.type == HighlightTokenType.SEMANTIC_TYPE && cppCode.substring(it.start, it.end) == "packet_id_t" })

        val jsonCode = """{"versionName": "1.0.4", "versionCode": 5, "enabled": true}"""
        val jsonSpans = CodeHighlighter.analyze(jsonCode, CodeLanguage.JSON)
        assertTrue(jsonSpans.any { it.type == HighlightTokenType.JSON_KEY })
        assertTrue(jsonSpans.any { it.type == HighlightTokenType.STRING })
        assertTrue(jsonSpans.any { it.type == HighlightTokenType.NUMBER })
        assertTrue(jsonSpans.any { it.type == HighlightTokenType.KEYWORD })

        val xmlCode = """<!-- comment --><manifest package="com.droidsvn.app" />"""
        val xmlSpans = CodeHighlighter.analyze(xmlCode, CodeLanguage.XML)
        assertTrue(xmlSpans.any { it.type == HighlightTokenType.COMMENT })
        assertTrue(xmlSpans.any { it.type == HighlightTokenType.TAG_NAME && xmlCode.substring(it.start, it.end) == "manifest" })
        assertTrue(xmlSpans.any { it.type == HighlightTokenType.ATTR_NAME && xmlCode.substring(it.start, it.end) == "package" })
    }
}
