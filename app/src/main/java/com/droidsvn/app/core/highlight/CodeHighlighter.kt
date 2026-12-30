package com.droidsvn.app.core.highlight

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

enum class CodeLanguage(val displayName: String) {
    KOTLIN("Kotlin"),
    JAVA("Java"),
    CPP("C / C++"),
    CSHARP("C#"),
    PYTHON("Python"),
    JAVASCRIPT("JavaScript"),
    TYPESCRIPT("TypeScript"),
    GO("Go"),
    RUST("Rust"),
    SWIFT("Swift"),
    XML("XML / HTML"),
    JSON("JSON"),
    YAML("YAML"),
    SQL("SQL"),
    SHELL("Shell"),
    GRADLE("Gradle / Groovy"),
    PROPERTIES("Properties / INI"),
    CSS("CSS / SCSS"),
    MARKDOWN("Markdown"),
    LUA("Lua"),
    PROTO("Protobuf"),
    PLAIN("Plain Text")
}

enum class HighlightTokenType {
    KEYWORD,
    CONTROL_KEYWORD,
    TYPE_BUILTIN,
    SEMANTIC_TYPE,
    SEMANTIC_FUNCTION,
    SEMANTIC_CONSTANT,
    SEMANTIC_PROPERTY,
    SEMANTIC_PARAMETER,
    STRING,
    NUMBER,
    COMMENT,
    ANNOTATION,
    TAG_NAME,
    ATTR_NAME,
    JSON_KEY,
    HEADING
}

data class HighlightSpan(
    val start: Int,
    val end: Int,
    val type: HighlightTokenType
)

/**
 * VS Code Dark+ / Light+ inspired color palette for syntax + semantic highlighting.
 */
data class CodeHighlightPalette(
    val keyword: Color,
    val controlKeyword: Color,
    val builtinType: Color,
    val semanticType: Color,
    val semanticFunction: Color,
    val semanticConstant: Color,
    val semanticProperty: Color,
    val semanticParameter: Color,
    val string: Color,
    val number: Color,
    val comment: Color,
    val annotation: Color,
    val tagName: Color,
    val attrName: Color,
    val jsonKey: Color,
    val heading: Color
) {
    fun styleFor(type: HighlightTokenType): SpanStyle = when (type) {
        HighlightTokenType.KEYWORD -> SpanStyle(color = keyword, fontWeight = FontWeight.Medium)
        HighlightTokenType.CONTROL_KEYWORD -> SpanStyle(color = controlKeyword, fontWeight = FontWeight.Medium)
        HighlightTokenType.TYPE_BUILTIN -> SpanStyle(color = builtinType)
        HighlightTokenType.SEMANTIC_TYPE -> SpanStyle(color = semanticType)
        HighlightTokenType.SEMANTIC_FUNCTION -> SpanStyle(color = semanticFunction)
        HighlightTokenType.SEMANTIC_CONSTANT -> SpanStyle(color = semanticConstant, fontWeight = FontWeight.Medium)
        HighlightTokenType.SEMANTIC_PROPERTY -> SpanStyle(color = semanticProperty)
        HighlightTokenType.SEMANTIC_PARAMETER -> SpanStyle(color = semanticParameter, fontStyle = FontStyle.Italic)
        HighlightTokenType.STRING -> SpanStyle(color = string)
        HighlightTokenType.NUMBER -> SpanStyle(color = number)
        HighlightTokenType.COMMENT -> SpanStyle(color = comment, fontStyle = FontStyle.Italic)
        HighlightTokenType.ANNOTATION -> SpanStyle(color = annotation)
        HighlightTokenType.TAG_NAME -> SpanStyle(color = tagName, fontWeight = FontWeight.Medium)
        HighlightTokenType.ATTR_NAME -> SpanStyle(color = attrName)
        HighlightTokenType.JSON_KEY -> SpanStyle(color = jsonKey)
        HighlightTokenType.HEADING -> SpanStyle(color = heading, fontWeight = FontWeight.Bold)
    }

    companion object {
        // VS Code Dark+ inspired
        val Dark = CodeHighlightPalette(
            keyword = Color(0xFF569CD6),
            controlKeyword = Color(0xFFC586C0),
            builtinType = Color(0xFF4EC9B0),
            semanticType = Color(0xFF4EC9B0),
            semanticFunction = Color(0xFFDCDCAA),
            semanticConstant = Color(0xFF4FC1FF),
            semanticProperty = Color(0xFF9CDCFE),
            semanticParameter = Color(0xFF9CDCFE),
            string = Color(0xFFCE9178),
            number = Color(0xFFB5CEA8),
            comment = Color(0xFF6A9955),
            annotation = Color(0xFFD7BA7D),
            tagName = Color(0xFF569CD6),
            attrName = Color(0xFF9CDCFE),
            jsonKey = Color(0xFF9CDCFE),
            heading = Color(0xFF569CD6)
        )

        // VS Code Light+ inspired
        val Light = CodeHighlightPalette(
            keyword = Color(0xFF0000FF),
            controlKeyword = Color(0xFFAF00DB),
            builtinType = Color(0xFF267F99),
            semanticType = Color(0xFF267F99),
            semanticFunction = Color(0xFF795E26),
            semanticConstant = Color(0xFF0070C1),
            semanticProperty = Color(0xFF001080),
            semanticParameter = Color(0xFF1F377F),
            string = Color(0xFFA31515),
            number = Color(0xFF098658),
            comment = Color(0xFF008000),
            annotation = Color(0xFF806000),
            tagName = Color(0xFF800000),
            attrName = Color(0xFFE50000),
            jsonKey = Color(0xFF0451A5),
            heading = Color(0xFF0000FF)
        )
    }
}

data class SemanticSymbolTable(
    val types: Set<String> = emptySet(),
    val functions: Set<String> = emptySet(),
    val constants: Set<String> = emptySet(),
    val properties: Set<String> = emptySet(),
    val parameters: Set<String> = emptySet()
)

object CodeHighlighter {
    private const val MAX_FULL_HIGHLIGHT_CHARS = 120_000

    fun detectLanguage(fileNameOrPath: String): CodeLanguage {
        val baseName = fileNameOrPath.substringAfterLast('/').substringAfterLast('\\')
        val lowerName = baseName.lowercase()

        when (lowerName) {
            "makefile", "gnumakefile", "dockerfile", "jenkinsfile", "cmakelists.txt", ".bashrc", ".zshrc", ".profile" ->
                return CodeLanguage.SHELL
            "gradlew", "gradlew.bat" -> return CodeLanguage.SHELL
            ".gitignore", ".svnignore", "gradle.properties", "local.properties", "keystore.properties" ->
                return CodeLanguage.PROPERTIES
        }

        return when (lowerName.substringAfterLast('.', "")) {
            "kt", "kts" -> CodeLanguage.KOTLIN
            "java" -> CodeLanguage.JAVA
            "c", "h", "cpp", "cc", "cxx", "hpp", "hh", "hxx", "inl" -> CodeLanguage.CPP
            "cs" -> CodeLanguage.CSHARP
            "py", "pyw", "pyi" -> CodeLanguage.PYTHON
            "js", "mjs", "cjs", "jsx" -> CodeLanguage.JAVASCRIPT
            "ts", "mts", "cts", "tsx" -> CodeLanguage.TYPESCRIPT
            "go" -> CodeLanguage.GO
            "rs" -> CodeLanguage.RUST
            "swift" -> CodeLanguage.SWIFT
            "xml", "html", "htm", "xhtml", "svg", "plist", "xaml", "csproj", "vcxproj", "props", "targets" -> CodeLanguage.XML
            "json", "jsonc", "arb" -> CodeLanguage.JSON
            "yml", "yaml" -> CodeLanguage.YAML
            "sql" -> CodeLanguage.SQL
            "sh", "bash", "zsh", "fish", "mk", "cmake", "bat", "cmd", "ps1" -> CodeLanguage.SHELL
            "gradle", "groovy" -> CodeLanguage.GRADLE
            "properties", "ini", "cfg", "conf", "toml", "env", "pro" -> CodeLanguage.PROPERTIES
            "css", "scss", "sass", "less" -> CodeLanguage.CSS
            "md", "markdown" -> CodeLanguage.MARKDOWN
            "lua" -> CodeLanguage.LUA
            "proto" -> CodeLanguage.PROTO
            else -> CodeLanguage.PLAIN
        }
    }

    /**
     * Produces lexical syntax spans + document-level semantic spans.
     */
    fun analyze(text: String, language: CodeLanguage): List<HighlightSpan> {
        if (text.isEmpty() || language == CodeLanguage.PLAIN || text.length > MAX_FULL_HIGHLIGHT_CHARS) {
            return emptyList()
        }
        return when (language) {
            CodeLanguage.XML -> highlightXml(text)
            CodeLanguage.JSON -> highlightJson(text)
            CodeLanguage.YAML -> highlightYaml(text)
            CodeLanguage.PROPERTIES -> highlightProperties(text)
            CodeLanguage.MARKDOWN -> highlightMarkdown(text)
            CodeLanguage.CSS -> highlightCss(text)
            else -> {
                val symbols = extractSemanticSymbols(text, language)
                highlightCodeLanguage(text, language, symbols)
            }
        }
    }

    fun highlight(
        text: String,
        fileNameOrPath: String,
        isDarkTheme: Boolean
    ): AnnotatedString {
        val lang = detectLanguage(fileNameOrPath)
        val palette = if (isDarkTheme) CodeHighlightPalette.Dark else CodeHighlightPalette.Light
        return highlight(text, lang, palette)
    }

    fun highlight(
        text: String,
        language: CodeLanguage,
        palette: CodeHighlightPalette
    ): AnnotatedString {
        val spans = analyze(text, language)
        if (spans.isEmpty()) return AnnotatedString(text)
        return buildAnnotatedString {
            append(text)
            for (span in spans) {
                val s = span.start.coerceIn(0, text.length)
                val e = span.end.coerceIn(s, text.length)
                if (e > s) {
                    addStyle(palette.styleFor(span.type), s, e)
                }
            }
        }
    }

    fun createVisualTransformation(
        language: CodeLanguage,
        palette: CodeHighlightPalette
    ): VisualTransformation = VisualTransformation { annotated ->
        TransformedText(
            text = highlight(annotated.text, language, palette),
            offsetMapping = OffsetMapping.Identity
        )
    }

    /**
     * Document-level semantic pass: extracts declared types, functions, constants,
     * properties, and function parameters so all references in the document receive
     * semantic coloring.
     */
    fun extractSemanticSymbols(text: String, language: CodeLanguage): SemanticSymbolTable {
        val types = HashSet<String>()
        val functions = HashSet<String>()
        val constants = HashSet<String>()
        val properties = HashSet<String>()
        val parameters = HashSet<String>()

        // 1. Type / Class / Struct / Interface / Enum / Typedef / Namespace declarations
        TYPE_DECL_REGEX.findAll(text).forEach { m ->
            val name = m.groupValues[2]
            if (name.length > 1) types.add(name)
        }
        if (language == CodeLanguage.CPP) {
            CPP_TYPEDEF_REGEX.findAll(text).forEach { m ->
                val name = m.groupValues[1]
                if (name.length > 1) types.add(name)
            }
            CPP_DEFINE_REGEX.findAll(text).forEach { m ->
                val name = m.groupValues[1]
                if (name.length > 1) constants.add(name)
            }
        }

        // 2. Function / Method declarations
        when (language) {
            CodeLanguage.KOTLIN, CodeLanguage.SWIFT -> {
                KOTLIN_FUN_REGEX.findAll(text).forEach { m ->
                    functions.add(m.groupValues[1])
                    extractParamNames(m.groupValues[2], parameters)
                }
            }
            CodeLanguage.PYTHON -> {
                PYTHON_DEF_REGEX.findAll(text).forEach { m ->
                    functions.add(m.groupValues[1])
                    extractPythonParams(m.groupValues[2], parameters)
                }
            }
            CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT, CodeLanguage.LUA -> {
                JS_FUN_REGEX.findAll(text).forEach { m ->
                    functions.add(m.groupValues[1])
                    extractPythonParams(m.groupValues[2], parameters)
                }
            }
            CodeLanguage.GO -> {
                GO_FUNC_REGEX.findAll(text).forEach { m ->
                    functions.add(m.groupValues[1])
                }
            }
            CodeLanguage.RUST -> {
                RUST_FN_REGEX.findAll(text).forEach { m ->
                    functions.add(m.groupValues[1])
                    extractParamNames(m.groupValues[2], parameters)
                }
            }
            CodeLanguage.JAVA, CodeLanguage.CPP, CodeLanguage.CSHARP -> {
                C_STYLE_FUNC_REGEX.findAll(text).forEach { m ->
                    val name = m.groupValues[1]
                    if (name !in CONTROL_KEYWORDS_COMMON) {
                        functions.add(name)
                    }
                }
            }
            else -> Unit
        }

        // 3. Constants & properties
        CONST_DECL_REGEX.findAll(text).forEach { m ->
            val name = m.groupValues[2]
            if (name.length > 1) constants.add(name)
        }
        PROP_DECL_REGEX.findAll(text).forEach { m ->
            val name = m.groupValues[2]
            if (name.length > 1 && name !in constants) properties.add(name)
        }

        return SemanticSymbolTable(
            types = types,
            functions = functions,
            constants = constants,
            properties = properties,
            parameters = parameters
        )
    }

    private fun extractParamNames(paramList: String, out: MutableSet<String>) {
        if (paramList.isBlank()) return
        PARAM_COLON_REGEX.findAll(paramList).forEach { m ->
            val name = m.groupValues[1]
            if (name.length > 1) out.add(name)
        }
    }

    private fun extractPythonParams(paramList: String, out: MutableSet<String>) {
        if (paramList.isBlank()) return
        paramList.split(',').forEach { seg ->
            val cleaned = seg.trim().removePrefix("*").removePrefix("*")
                .substringBefore(':').substringBefore('=').trim()
            if (cleaned.length > 1 && cleaned != "self" && cleaned != "cls" && cleaned.all { it.isLetterOrDigit() || it == '_' }) {
                out.add(cleaned)
            }
        }
    }

    private fun highlightCodeLanguage(
        text: String,
        language: CodeLanguage,
        symbols: SemanticSymbolTable
    ): List<HighlightSpan> {
        val spans = ArrayList<HighlightSpan>(text.length / 8)
        val n = text.length
        val keywords = keywordsFor(language)
        val controlKeywords = controlKeywordsFor(language)
        val builtinTypes = builtinTypesFor(language)
        val supportsHashComment = language in setOf(CodeLanguage.PYTHON, CodeLanguage.SHELL, CodeLanguage.GRADLE)
        val supportsDashComment = language in setOf(CodeLanguage.SQL, CodeLanguage.LUA)
        val supportsSlashComment = !supportsHashComment && language != CodeLanguage.LUA && language != CodeLanguage.SQL
        val supportsPreprocessor = language == CodeLanguage.CPP || language == CodeLanguage.CSHARP

        var i = 0
        while (i < n) {
            val c = text[i]

            // 1. Line comments
            if ((supportsSlashComment || language == CodeLanguage.GRADLE) && c == '/' && i + 1 < n && text[i + 1] == '/') {
                val start = i
                i += 2
                while (i < n && text[i] != '\n') i++
                spans.add(HighlightSpan(start, i, HighlightTokenType.COMMENT))
                continue
            }
            if (supportsDashComment && c == '-' && i + 1 < n && text[i + 1] == '-') {
                val start = i
                i += 2
                while (i < n && text[i] != '\n') i++
                spans.add(HighlightSpan(start, i, HighlightTokenType.COMMENT))
                continue
            }
            if (supportsHashComment && c == '#') {
                val start = i
                i++
                while (i < n && text[i] != '\n') i++
                spans.add(HighlightSpan(start, i, HighlightTokenType.COMMENT))
                continue
            }

            // 2. Block comments /* ... */
            if ((supportsSlashComment || language == CodeLanguage.SQL || language == CodeLanguage.GRADLE) &&
                c == '/' && i + 1 < n && text[i + 1] == '*'
            ) {
                val start = i
                i += 2
                while (i + 1 < n && !(text[i] == '*' && text[i + 1] == '/')) i++
                i = if (i + 1 < n) i + 2 else n
                spans.add(HighlightSpan(start, i, HighlightTokenType.COMMENT))
                continue
            }

            // 3. C/C++/C# preprocessor directives (#include, #define, #ifdef, #pragma)
            if (supportsPreprocessor && c == '#') {
                val start = i
                i++
                while (i < n && (text[i] == ' ' || text[i] == '\t')) i++
                while (i < n && (text[i].isLetterOrDigit() || text[i] == '_')) i++
                spans.add(HighlightSpan(start, i, HighlightTokenType.ANNOTATION))
                continue
            }

            // 4. Annotations / Decorators (@Composable, @Override, @dataclass)
            if (c == '@' && i + 1 < n && (text[i + 1].isLetter() || text[i + 1] == '_')) {
                val start = i
                i++
                while (i < n && (text[i].isLetterOrDigit() || text[i] == '_' || text[i] == '.')) i++
                spans.add(HighlightSpan(start, i, HighlightTokenType.ANNOTATION))
                continue
            }

            // 5. Triple-quoted strings (""" or ''')
            if ((c == '"' || c == '\'') && i + 2 < n && text[i + 1] == c && text[i + 2] == c) {
                val start = i
                val quote = c
                i += 3
                while (i + 2 < n && !(text[i] == quote && text[i + 1] == quote && text[i + 2] == quote)) {
                    i++
                }
                i = if (i + 2 < n) i + 3 else n
                spans.add(HighlightSpan(start, i, HighlightTokenType.STRING))
                continue
            }

            // 6. Standard strings & backtick template literals
            if (c == '"' || c == '\'' || (c == '`' && language in setOf(CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT, CodeLanguage.GO, CodeLanguage.SHELL))) {
                val start = i
                val quote = c
                i++
                while (i < n && text[i] != quote) {
                    if (text[i] == '\\' && i + 1 < n) {
                        i += 2
                    } else if (text[i] == '\n' && quote != '`') {
                        break
                    } else {
                        i++
                    }
                }
                if (i < n && text[i] == quote) i++
                spans.add(HighlightSpan(start, i, HighlightTokenType.STRING))
                continue
            }

            // 7. Numbers (hex 0x..., binary 0b..., float, int with underscores)
            if (c.isDigit() && (i == 0 || !isIdentPart(text[i - 1]))) {
                val start = i
                i++
                while (i < n && (text[i].isLetterOrDigit() || text[i] == '_' || text[i] == '.')) {
                    if (text[i] == '.' && (i + 1 >= n || !text[i + 1].isDigit())) break
                    i++
                }
                spans.add(HighlightSpan(start, i, HighlightTokenType.NUMBER))
                continue
            }

            // 8. Identifiers -> Syntax + Semantic Classification
            if (c.isLetter() || c == '_') {
                val start = i
                i++
                while (i < n && isIdentPart(text[i])) i++
                val word = text.substring(start, i)
                val lookupWord = if (language == CodeLanguage.SQL) word.uppercase() else word

                // Lookahead for function call '(' and lookbehind for member access '.' / '->' / '::'
                var nextNonWs = i
                while (nextNonWs < n && (text[nextNonWs] == ' ' || text[nextNonWs] == '\t')) nextNonWs++
                val isCallSite = nextNonWs < n && text[nextNonWs] == '('
                val isMemberAccess = start >= 1 && (
                    text[start - 1] == '.' ||
                        (start >= 2 && text[start - 2] == '-' && text[start - 1] == '>')
                    )

                val tokenType = when {
                    lookupWord in controlKeywords -> HighlightTokenType.CONTROL_KEYWORD
                    lookupWord in keywords -> HighlightTokenType.KEYWORD
                    lookupWord in builtinTypes -> HighlightTokenType.TYPE_BUILTIN
                    word in symbols.types -> HighlightTokenType.SEMANTIC_TYPE
                    word in symbols.constants || isScreamingConstant(word) -> HighlightTokenType.SEMANTIC_CONSTANT
                    word in symbols.functions || isCallSite -> HighlightTokenType.SEMANTIC_FUNCTION
                    isMemberAccess && word[0].isLowerCase() -> HighlightTokenType.SEMANTIC_PROPERTY
                    word in symbols.parameters -> HighlightTokenType.SEMANTIC_PARAMETER
                    word in symbols.properties -> HighlightTokenType.SEMANTIC_PROPERTY
                    word.length > 1 && word[0].isUpperCase() && word.any { it.isLowerCase() } -> HighlightTokenType.SEMANTIC_TYPE
                    else -> null
                }
                if (tokenType != null) {
                    spans.add(HighlightSpan(start, i, tokenType))
                }
                continue
            }

            i++
        }
        return spans
    }

    private fun highlightXml(text: String): List<HighlightSpan> {
        val spans = ArrayList<HighlightSpan>()
        val n = text.length
        var i = 0
        while (i < n) {
            if (text.startsWith("<!--", i)) {
                val end = text.indexOf("-->", i + 4).let { if (it < 0) n else it + 3 }
                spans.add(HighlightSpan(i, end, HighlightTokenType.COMMENT))
                i = end
                continue
            }
            if (text[i] == '<') {
                val close = text.indexOf('>', i + 1).let { if (it < 0) n else it + 1 }
                var j = i + 1
                if (j < close && (text[j] == '/' || text[j] == '?' || text[j] == '!')) j++
                val tagStart = j
                while (j < close && !text[j].isWhitespace() && text[j] != '>' && text[j] != '/') j++
                if (j > tagStart) {
                    spans.add(HighlightSpan(tagStart, j, HighlightTokenType.TAG_NAME))
                }
                while (j < close) {
                    val ch = text[j]
                    if (ch == '"' || ch == '\'') {
                        val s = j
                        j++
                        while (j < close && text[j] != ch) j++
                        if (j < close) j++
                        spans.add(HighlightSpan(s, j, HighlightTokenType.STRING))
                    } else if (ch.isLetter() || ch == '_' || ch == ':') {
                        val s = j
                        while (j < close && (text[j].isLetterOrDigit() || text[j] in ":-_.")) j++
                        var k = j
                        while (k < close && text[k].isWhitespace()) k++
                        if (k < close && text[k] == '=') {
                            spans.add(HighlightSpan(s, j, HighlightTokenType.ATTR_NAME))
                        }
                    } else {
                        j++
                    }
                }
                i = close
                continue
            }
            i++
        }
        return spans
    }

    private fun highlightJson(text: String): List<HighlightSpan> {
        val spans = ArrayList<HighlightSpan>()
        val n = text.length
        var i = 0
        while (i < n) {
            val c = text[i]
            if (c == '/' && i + 1 < n && text[i + 1] == '/') {
                val s = i
                while (i < n && text[i] != '\n') i++
                spans.add(HighlightSpan(s, i, HighlightTokenType.COMMENT))
                continue
            }
            if (c == '"') {
                val s = i
                i++
                while (i < n && text[i] != '"') {
                    i += if (text[i] == '\\' && i + 1 < n) 2 else 1
                }
                if (i < n) i++
                var k = i
                while (k < n && text[k].isWhitespace()) k++
                val isKey = k < n && text[k] == ':'
                spans.add(HighlightSpan(s, i, if (isKey) HighlightTokenType.JSON_KEY else HighlightTokenType.STRING))
                continue
            }
            if (c.isDigit() || (c == '-' && i + 1 < n && text[i + 1].isDigit())) {
                val s = i
                i++
                while (i < n && (text[i].isDigit() || text[i] in ".eE+-")) i++
                spans.add(HighlightSpan(s, i, HighlightTokenType.NUMBER))
                continue
            }
            if (c.isLetter()) {
                val s = i
                while (i < n && text[i].isLetter()) i++
                val word = text.substring(s, i)
                if (word == "true" || word == "false" || word == "null") {
                    spans.add(HighlightSpan(s, i, HighlightTokenType.KEYWORD))
                }
                continue
            }
            i++
        }
        return spans
    }

    private fun highlightYaml(text: String): List<HighlightSpan> {
        val spans = ArrayList<HighlightSpan>()
        var offset = 0
        text.lineSequence().forEach { line ->
            val trimmed = line.trimStart()
            val indent = line.length - trimmed.length
            if (trimmed.startsWith("#")) {
                spans.add(HighlightSpan(offset + indent, offset + line.length, HighlightTokenType.COMMENT))
            } else {
                val colonIdx = line.indexOf(':')
                if (colonIdx > indent && (colonIdx + 1 == line.length || line[colonIdx + 1] == ' ')) {
                    val keyStart = offset + indent + if (trimmed.startsWith("- ")) 2 else 0
                    if (offset + colonIdx > keyStart) {
                        spans.add(HighlightSpan(keyStart, offset + colonIdx, HighlightTokenType.JSON_KEY))
                    }
                    val valueRaw = line.substring(colonIdx + 1)
                    val valueTrim = valueRaw.trim()
                    val valStart = offset + colonIdx + 1 + (valueRaw.length - valueRaw.trimStart().length)
                    if (valueTrim.isNotEmpty()) {
                        val commentPos = valueTrim.indexOf(" #")
                        val valOnly = if (commentPos >= 0) valueTrim.substring(0, commentPos).trimEnd() else valueTrim
                        val valType = when {
                            valOnly in setOf("true", "false", "null", "yes", "no", "~") -> HighlightTokenType.KEYWORD
                            valOnly.matches(NUMBER_ONLY_REGEX) -> HighlightTokenType.NUMBER
                            valOnly.startsWith("\"") || valOnly.startsWith("'") -> HighlightTokenType.STRING
                            else -> HighlightTokenType.STRING
                        }
                        if (valOnly.isNotEmpty()) {
                            spans.add(HighlightSpan(valStart, valStart + valOnly.length, valType))
                        }
                        if (commentPos >= 0) {
                            spans.add(HighlightSpan(valStart + commentPos + 1, offset + line.length, HighlightTokenType.COMMENT))
                        }
                    }
                }
            }
            offset += line.length + 1
        }
        return spans
    }

    private fun highlightProperties(text: String): List<HighlightSpan> {
        val spans = ArrayList<HighlightSpan>()
        var offset = 0
        text.lineSequence().forEach { line ->
            val trimmed = line.trimStart()
            val indent = line.length - trimmed.length
            when {
                trimmed.startsWith("#") || trimmed.startsWith("!") || trimmed.startsWith(";") -> {
                    spans.add(HighlightSpan(offset + indent, offset + line.length, HighlightTokenType.COMMENT))
                }
                trimmed.startsWith("[") && trimmed.endsWith("]") -> {
                    spans.add(HighlightSpan(offset + indent, offset + line.length, HighlightTokenType.HEADING))
                }
                else -> {
                    val eqIdx = line.indexOf('=')
                    if (eqIdx > indent) {
                        spans.add(HighlightSpan(offset + indent, offset + eqIdx, HighlightTokenType.JSON_KEY))
                        val valuePart = line.substring(eqIdx + 1).trim()
                        val valType = when {
                            valuePart in setOf("true", "false") -> HighlightTokenType.KEYWORD
                            valuePart.matches(NUMBER_ONLY_REGEX) -> HighlightTokenType.NUMBER
                            else -> HighlightTokenType.STRING
                        }
                        if (eqIdx + 1 < line.length) {
                            spans.add(HighlightSpan(offset + eqIdx + 1, offset + line.length, valType))
                        }
                    }
                }
            }
            offset += line.length + 1
        }
        return spans
    }

    private fun highlightCss(text: String): List<HighlightSpan> {
        val spans = ArrayList<HighlightSpan>()
        val n = text.length
        var i = 0
        while (i < n) {
            if (text.startsWith("/*", i)) {
                val end = text.indexOf("*/", i + 2).let { if (it < 0) n else it + 2 }
                spans.add(HighlightSpan(i, end, HighlightTokenType.COMMENT))
                i = end
                continue
            }
            if (text[i] == '"' || text[i] == '\'') {
                val q = text[i]
                val s = i++
                while (i < n && text[i] != q) i++
                if (i < n) i++
                spans.add(HighlightSpan(s, i, HighlightTokenType.STRING))
                continue
            }
            if (text[i] == '#' && i + 1 < n && text[i + 1].isLetterOrDigit()) {
                val s = i++
                while (i < n && text[i].isLetterOrDigit()) i++
                spans.add(HighlightSpan(s, i, HighlightTokenType.NUMBER))
                continue
            }
            if (text[i] == '@' && i + 1 < n && text[i + 1].isLetter()) {
                val s = i++
                while (i < n && (text[i].isLetterOrDigit() || text[i] == '-')) i++
                spans.add(HighlightSpan(s, i, HighlightTokenType.CONTROL_KEYWORD))
                continue
            }
            if (text[i].isLetter() || text[i] == '-') {
                val s = i++
                while (i < n && (text[i].isLetterOrDigit() || text[i] == '-')) i++
                var k = i
                while (k < n && text[k] == ' ') k++
                if (k < n && text[k] == ':') {
                    spans.add(HighlightSpan(s, i, HighlightTokenType.ATTR_NAME))
                }
                continue
            }
            i++
        }
        return spans
    }

    private fun highlightMarkdown(text: String): List<HighlightSpan> {
        val spans = ArrayList<HighlightSpan>()
        var offset = 0
        var inCodeBlock = false
        text.lineSequence().forEach { line ->
            val trimmed = line.trimStart()
            if (trimmed.startsWith("```")) {
                inCodeBlock = !inCodeBlock
                spans.add(HighlightSpan(offset, offset + line.length, HighlightTokenType.ANNOTATION))
            } else if (inCodeBlock) {
                spans.add(HighlightSpan(offset, offset + line.length, HighlightTokenType.STRING))
            } else if (trimmed.startsWith("#")) {
                spans.add(HighlightSpan(offset, offset + line.length, HighlightTokenType.HEADING))
            } else if (trimmed.startsWith(">")) {
                spans.add(HighlightSpan(offset, offset + line.length, HighlightTokenType.COMMENT))
            } else {
                // Inline `code`
                INLINE_CODE_REGEX.findAll(line).forEach { m ->
                    spans.add(HighlightSpan(offset + m.range.first, offset + m.range.last + 1, HighlightTokenType.STRING))
                }
                // Bold **text**
                MD_BOLD_REGEX.findAll(line).forEach { m ->
                    spans.add(HighlightSpan(offset + m.range.first, offset + m.range.last + 1, HighlightTokenType.KEYWORD))
                }
            }
            offset += line.length + 1
        }
        return spans
    }

    private fun isIdentPart(c: Char): Boolean = c.isLetterOrDigit() || c == '_'

    private fun isScreamingConstant(word: String): Boolean {
        if (word.length < 2) return false
        var hasLetter = false
        for (ch in word) {
            if (ch.isLowerCase()) return false
            if (ch.isUpperCase()) hasLetter = true
        }
        return hasLetter
    }

    private fun keywordsFor(lang: CodeLanguage): Set<String> = when (lang) {
        CodeLanguage.KOTLIN -> setOf(
            "package", "import", "class", "interface", "object", "fun", "val", "var", "const",
            "data", "sealed", "enum", "annotation", "companion", "inner", "open", "abstract",
            "override", "private", "protected", "public", "internal", "lateinit", "suspend",
            "inline", "noinline", "crossinline", "reified", "tailrec", "operator", "infix",
            "external", "actual", "expect", "typealias", "init", "constructor", "by", "where",
            "this", "super", "null", "true", "false", "is", "as", "in", "out", "vararg", "get", "set"
        )
        CodeLanguage.JAVA -> setOf(
            "package", "import", "class", "interface", "enum", "record", "extends", "implements",
            "public", "private", "protected", "static", "final", "abstract", "synchronized",
            "volatile", "transient", "native", "strictfp", "new", "this", "super", "instanceof",
            "null", "true", "false", "var", "sealed", "permits", "non-sealed", "default"
        )
        CodeLanguage.CPP -> setOf(
            "class", "struct", "union", "enum", "namespace", "using", "typedef", "template",
            "typename", "public", "private", "protected", "virtual", "override", "final",
            "static", "extern", "const", "constexpr", "consteval", "mutable", "volatile",
            "inline", "explicit", "friend", "operator", "new", "delete", "sizeof", "alignof",
            "decltype", "auto", "register", "thread_local", "noexcept", "this", "nullptr",
            "NULL", "true", "false", "concept", "requires", "co_await", "co_return", "co_yield"
        )
        CodeLanguage.CSHARP -> setOf(
            "namespace", "using", "class", "struct", "interface", "enum", "record", "delegate",
            "event", "public", "private", "protected", "internal", "static", "readonly", "const",
            "virtual", "override", "abstract", "sealed", "partial", "async", "await", "new",
            "this", "base", "null", "true", "false", "var", "out", "ref", "in", "params",
            "is", "as", "typeof", "nameof", "sizeof", "lock", "get", "set", "init"
        )
        CodeLanguage.PYTHON -> setOf(
            "def", "class", "lambda", "import", "from", "as", "global", "nonlocal", "del",
            "and", "or", "not", "is", "in", "None", "True", "False", "async", "await", "self", "cls"
        )
        CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT -> setOf(
            "function", "class", "extends", "implements", "interface", "type", "enum", "namespace",
            "const", "let", "var", "import", "export", "from", "default", "as", "new", "this",
            "super", "typeof", "instanceof", "in", "of", "delete", "void", "async", "await",
            "public", "private", "protected", "readonly", "abstract", "static", "declare",
            "null", "undefined", "true", "false", "keyof", "infer", "satisfies"
        )
        CodeLanguage.GO -> setOf(
            "package", "import", "func", "type", "struct", "interface", "map", "chan",
            "var", "const", "nil", "true", "false", "iota", "make", "new", "len", "cap"
        )
        CodeLanguage.RUST -> setOf(
            "fn", "struct", "enum", "trait", "impl", "type", "mod", "use", "pub", "crate",
            "super", "self", "Self", "let", "mut", "const", "static", "ref", "move", "async",
            "await", "unsafe", "extern", "where", "as", "in", "dyn", "true", "false"
        )
        CodeLanguage.SWIFT -> setOf(
            "import", "class", "struct", "enum", "protocol", "extension", "func", "init",
            "deinit", "let", "var", "typealias", "public", "private", "fileprivate", "internal",
            "open", "static", "final", "override", "mutating", "async", "await", "throws",
            "self", "Self", "super", "nil", "true", "false", "is", "as", "in", "where", "actor"
        )
        CodeLanguage.SQL -> setOf(
            "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE",
            "CREATE", "ALTER", "DROP", "TABLE", "INDEX", "VIEW", "DATABASE", "JOIN", "INNER",
            "LEFT", "RIGHT", "OUTER", "FULL", "ON", "AS", "AND", "OR", "NOT", "IN", "IS", "NULL",
            "ORDER", "BY", "GROUP", "HAVING", "LIMIT", "OFFSET", "DISTINCT", "UNION", "ALL",
            "PRIMARY", "KEY", "FOREIGN", "REFERENCES", "DEFAULT", "CONSTRAINT", "ASC", "DESC"
        )
        CodeLanguage.SHELL -> setOf(
            "function", "local", "export", "readonly", "declare", "typeset", "unset", "set",
            "shift", "source", "alias", "eval", "exec", "true", "false", "FROM", "RUN", "COPY",
            "ADD", "WORKDIR", "ENV", "ARG", "EXPOSE", "CMD", "ENTRYPOINT"
        )
        CodeLanguage.GRADLE -> setOf(
            "plugins", "dependencies", "repositories", "android", "buildTypes", "defaultConfig",
            "def", "class", "import", "package", "implementation", "testImplementation",
            "api", "compileOnly", "runtimeOnly", "true", "false", "null", "new", "final", "static"
        )
        CodeLanguage.LUA -> setOf(
            "function", "local", "end", "and", "or", "not", "nil", "true", "false", "in"
        )
        CodeLanguage.PROTO -> setOf(
            "syntax", "package", "import", "option", "message", "enum", "service", "rpc",
            "returns", "repeated", "optional", "required", "oneof", "map", "reserved", "public", "stream"
        )
        else -> emptySet()
    }

    private fun controlKeywordsFor(lang: CodeLanguage): Set<String> = when (lang) {
        CodeLanguage.SQL -> setOf("CASE", "WHEN", "THEN", "ELSE", "END", "BEGIN", "COMMIT", "ROLLBACK")
        CodeLanguage.SHELL -> setOf("if", "then", "else", "elif", "fi", "for", "while", "until", "do", "done", "case", "esac", "in", "return", "exit", "break", "continue")
        else -> CONTROL_KEYWORDS_COMMON
    }

    private fun builtinTypesFor(lang: CodeLanguage): Set<String> = when (lang) {
        CodeLanguage.KOTLIN -> setOf("Int", "Long", "Short", "Byte", "Float", "Double", "Boolean", "Char", "String", "Unit", "Any", "Nothing", "List", "MutableList", "Map", "MutableMap", "Set", "Array", "ByteArray")
        CodeLanguage.JAVA -> setOf("void", "boolean", "byte", "short", "int", "long", "float", "double", "char", "String", "Object", "Integer", "Long", "Boolean", "List", "Map", "Set")
        CodeLanguage.CPP -> setOf("void", "bool", "char", "wchar_t", "char8_t", "char16_t", "char32_t", "short", "int", "long", "float", "double", "signed", "unsigned", "size_t", "ssize_t", "int8_t", "int16_t", "int32_t", "int64_t", "uint8_t", "uint16_t", "uint32_t", "uint64_t", "string", "vector", "map", "unordered_map", "shared_ptr", "unique_ptr", "optional")
        CodeLanguage.CSHARP -> setOf("void", "bool", "byte", "sbyte", "short", "ushort", "int", "uint", "long", "ulong", "float", "double", "decimal", "char", "string", "object", "dynamic", "Task", "List", "Dictionary")
        CodeLanguage.PYTHON -> setOf("int", "float", "str", "bool", "bytes", "list", "dict", "set", "tuple", "object", "Any", "Optional", "List", "Dict")
        CodeLanguage.TYPESCRIPT -> setOf("string", "number", "boolean", "any", "unknown", "never", "void", "object", "symbol", "bigint", "Promise", "Array", "Record")
        CodeLanguage.GO -> setOf("bool", "string", "int", "int8", "int16", "int32", "int64", "uint", "uint8", "uint16", "uint32", "uint64", "uintptr", "byte", "rune", "float32", "float64", "error", "any")
        CodeLanguage.RUST -> setOf("bool", "char", "str", "i8", "i16", "i32", "i64", "i128", "isize", "u8", "u16", "u32", "u64", "u128", "usize", "f32", "f64", "String", "Vec", "Option", "Result", "Box")
        CodeLanguage.SWIFT -> setOf("Int", "Int64", "UInt", "Float", "Double", "Bool", "String", "Character", "Void", "Any", "Array", "Dictionary", "Set")
        CodeLanguage.PROTO -> setOf("double", "float", "int32", "int64", "uint32", "uint64", "sint32", "sint64", "fixed32", "fixed64", "sfixed32", "sfixed64", "bool", "string", "bytes")
        else -> emptySet()
    }

    private val CONTROL_KEYWORDS_COMMON = setOf(
        "if", "else", "elif", "switch", "case", "when", "match", "for", "while", "do",
        "loop", "break", "continue", "return", "throw", "throws", "try", "catch",
        "finally", "except", "raise", "yield", "defer", "go", "select", "goto", "with", "pass", "guard"
    )

    private val TYPE_DECL_REGEX = Regex(
        """\b(class|struct|interface|enum\s+class|enum|object|trait|protocol|record|typealias|type|message|service|union)\s+([A-Za-z_][A-Za-z0-9_]*)"""
    )
    private val CPP_TYPEDEF_REGEX = Regex("""\btypedef\s+[^;]+\b([A-Za-z_][A-Za-z0-9_]*)\s*;""")
    private val CPP_DEFINE_REGEX = Regex("""(?m)^\s*#\s*define\s+([A-Za-z_][A-Za-z0-9_]*)""")
    private val KOTLIN_FUN_REGEX = Regex("""\bfun\s+(?:<[^>]+>\s*)?(?:[A-Za-z0-9_.]+\.)?([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]{0,240})\)""")
    private val PYTHON_DEF_REGEX = Regex("""\bdef\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]{0,240})\)""")
    private val JS_FUN_REGEX = Regex("""\bfunction\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]{0,240})\)""")
    private val GO_FUNC_REGEX = Regex("""\bfunc\s+(?:\([^)]*\)\s*)?([A-Za-z_][A-Za-z0-9_]*)\s*\(""")
    private val RUST_FN_REGEX = Regex("""\bfn\s+([A-Za-z_][A-Za-z0-9_]*)\s*(?:<[^>]+>)?\s*\(([^)]{0,240})\)""")
    private val C_STYLE_FUNC_REGEX = Regex("""(?m)^[ \t]*(?:[A-Za-z0-9_:*&<>~\[\]]+[ \t]+)+([A-Za-z_][A-Za-z0-9_]*)\s*\([^;{}]*\)\s*(?:const\s*)?(?:override\s*)?(?:noexcept\s*)?\{""")
    private val CONST_DECL_REGEX = Regex("""\b(const\s+val|const|constexpr|static\s+final|static\s+readonly)\s+(?:[A-Za-z0-9_<>, ?*&]+\s+)?([A-Za-z_][A-Za-z0-9_]*)""")
    private val PROP_DECL_REGEX = Regex("""(?m)^\s*(?:private|protected|public|internal|override|lateinit|\s)*\b(val|var|let)\s+([A-Za-z_][A-Za-z0-9_]*)""")
    private val PARAM_COLON_REGEX = Regex("""\b([a-z_][A-Za-z0-9_]*)\s*:""")
    private val NUMBER_ONLY_REGEX = Regex("""^-?\d+(?:\.\d+)?$""")
    private val INLINE_CODE_REGEX = Regex("""`[^`]+`""")
    private val MD_BOLD_REGEX = Regex("""\*\*[^*]+\*\*""")
}
