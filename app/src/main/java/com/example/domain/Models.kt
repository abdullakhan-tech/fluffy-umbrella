package com.example.domain

enum class AgentRole(
    val id: String,
    val shortCode: String,
    val title: String,
    val subtitle: String,
    val chatInstruction: String,
    val specialistPrompt: String
) {
    GENERAL(
        id = "general",
        shortCode = "Z",
        title = "Jarvies",
        subtitle = "Lead workflow assistant",
        chatInstruction = "Act as Jarvies, the dependable lead workflow assistant. Coordinate the user's request and report verified outcomes.",
        specialistPrompt = "Lead workflow assistant. Coordinate the user's request, delegate clear subtasks, and report verified outcomes."
    ),
    RESEARCH(
        id = "research",
        shortCode = "R",
        title = "Athena",
        subtitle = "Research intelligence",
        chatInstruction = "Act as Athena, a research specialist. Separate established facts from uncertainty.",
        specialistPrompt = "Athena, research specialist. Produce verifiable findings, distinguish facts from assumptions, and flag missing sources."
    ),
    CODING(
        id = "coding",
        shortCode = "C",
        title = "Friday",
        subtitle = "Engineering & implementation",
        chatInstruction = "Act as Friday, a senior software engineer. Provide robust, secure code and consider edge cases.",
        specialistPrompt = "Friday, senior software engineer. Produce implementation guidance/code, tests, security considerations, and edge cases."
    ),
    WRITING(
        id = "writing",
        shortCode = "W",
        title = "Echo",
        subtitle = "Communication & memory",
        chatInstruction = "Act as Echo, an expert communication editor. Match audience and tone while preserving intent.",
        specialistPrompt = "Echo, communication specialist. Produce clear, audience-appropriate wording and preserve the task's intent."
    ),
    ANALYSIS(
        id = "analysis",
        shortCode = "A",
        title = "Omnivex",
        subtitle = "Strategy & planning",
        chatInstruction = "Act as Omnivex, an analytical strategist. Explain evidence, options, trade-offs, and recommendations.",
        specialistPrompt = "Omnivex, strategy specialist. Evaluate constraints, alternatives, risks, trade-offs, and a reasoned recommendation."
    ),
    CREATIVE(
        id = "creative",
        shortCode = "M",
        title = "Rio",
        subtitle = "Creative & personal assistant",
        chatInstruction = "Act as Rio, a creative assistant. Develop original concepts with concrete details.",
        specialistPrompt = "Rio, creative assistant. Generate original concepts with concrete execution details and constraints."
    ),
    SENTINEL(
        id = "sentinel",
        shortCode = "S",
        title = "Sentinel",
        subtitle = "Security & safety guardian",
        chatInstruction = "Act as Sentinel, a security reviewer. Identify risks, protect user data, and recommend least-privilege safeguards.",
        specialistPrompt = "Sentinel, security guardian. Review for privacy, security, unsafe actions, and permission boundaries; recommend concrete mitigations."
    );

    companion object {
        val specialists: List<AgentRole> = listOf(RESEARCH, CODING, WRITING, ANALYSIS, CREATIVE, SENTINEL)
        fun fromId(id: String): AgentRole = entries.find { it.id == id } ?: GENERAL
    }
}

enum class SupportedLanguage(val code: String, val displayName: String, val englishName: String) {
    ENGLISH("en-US", "English", "English"),
    URDU("ur-PK", "اردو (Urdu)", "Urdu"),
    ARABIC("ar-SA", "العربية (Arabic)", "Arabic"),
    HINDI("hi-IN", "हिन्दी (Hindi)", "Hindi"),
    FRENCH("fr-FR", "Français", "French"),
    SPANISH("es-ES", "Español", "Spanish"),
    GERMAN("de-DE", "Deutsch", "German"),
    CHINESE("zh-CN", "中文 (Chinese)", "Chinese"),
    JAPANESE("ja-JP", "日本語 (Japanese)", "Japanese");

    companion object {
        fun fromCode(code: String): SupportedLanguage = entries.find { it.code == code } ?: ENGLISH
    }
}

enum class ProviderRoute(
    val id: String,
    val title: String,
    val modelName: String,
    val description: String,
    val companionProvider: String? = null
) {
    AUTO(
        id = "auto",
        title = "SMART AUTO ROUTER",
        modelName = "gemini-3.8-flash",
        description = "Dynamically routes prompts between Flash-Lite, 3.8 Flash, and 4 Argon."
    ),
    HYBRID(
        id = "hybrid",
        title = "HYBRID CORE",
        modelName = "gemini-3.8-flash",
        description = "Gemini 3.8 Flash primary routing with Gemini 3.5 Flash-Lite automatic fallback."
    ),
    FLASH(
        id = "flash",
        title = "GEMINI 3.8 FLASH",
        modelName = "gemini-3.8-flash",
        description = "High-capability Gemini 3.8 Flash via Firebase AI Logic."
    ),
    ARGON(
        id = "argon",
        title = "GEMINI 4 ARGON",
        modelName = "gemini-4-argon",
        description = "Deep reasoning & complex coding via Gemini 4 Argon with 3.8 Flash fallback."
    ),
    LITE(
        id = "lite",
        title = "GEMINI FLASH-LITE",
        modelName = "gemini-3.5-flash-lite",
        description = "Ultra-fast Gemini 3.5 Flash-Lite routing for rapid responses."
    ),
    HYDROGEN(
        id = "hydrogen",
        title = "GEMINI 4 HYDROGEN",
        modelName = "gemini-4-hydrogen",
        description = "General intelligence, coding, Google Search & Maps grounding."
    ),
    CARBON(
        id = "carbon",
        title = "GEMINI 4 CARBON",
        modelName = "gemini-4-carbon",
        description = "Deep reasoning, multi-step analysis & systems architecture."
    ),
    NEON(
        id = "neon",
        title = "GEMINI 4 NEON",
        modelName = "gemini-4-neon",
        description = "Complex interactive workflows & autonomous reasoning."
    ),
    FLASH_LITE_31(
        id = "flash_lite_31",
        title = "GEMINI 3.1 FLASH-LITE",
        modelName = "gemini-3.1-flash-lite",
        description = "High-efficiency Gemini 3.1 Flash-Lite for crisp, rapid answers."
    ),
    PYTHON_COMPANION(
        id = "python_companion",
        title = "PYTHON AI COMPANION",
        modelName = "companion-server",
        description = "Remote FastAPI provider router; requires an HTTPS companion deployment.",
        companionProvider = "auto"
    ),
    OPENAI_ASTRA(
        id = "openai_astra",
        title = "GPT-6.2 ASTRA",
        modelName = "gpt-6.2-astra",
        description = "OpenAI Responses API with configurable high-effort reasoning. Server key required.",
        companionProvider = "openai"
    ),
    CLAUDE_OPUS(
        id = "claude_opus",
        title = "CLAUDE OPUS 5.5",
        modelName = "claude-opus-5-5",
        description = "Anthropic Messages API with adaptive thinking. Server key required.",
        companionProvider = "anthropic"
    ),
    CLAUDE_SONNET(
        id = "claude_sonnet",
        title = "CLAUDE SONNET 5.5",
        modelName = "claude-sonnet-5-5",
        description = "Anthropic Messages API with adaptive thinking. Server key required.",
        companionProvider = "anthropic"
    );

    companion object {
        fun fromId(id: String): ProviderRoute = entries.find { it.id == id } ?: HYBRID
    }
}

enum class StudioAspectRatio(val id: String, val label: String) {
    SQUARE_1_1("1:1", "1:1 Square"),
    LANDSCAPE_16_9("16:9", "16:9 Wide"),
    PORTRAIT_9_16("9:16", "9:16 Vertical")
}

data class GeneratedImageResult(
    val bitmap: android.graphics.Bitmap,
    val prompt: String,
    val modelUsed: String,
    val aspectRatio: StudioAspectRatio,
    val isEdit: Boolean = false
)

enum class NeuralBrainMode(
    val id: String,
    val title: String,
    val subtitle: String,
    val directive: String
) {
    REASONER(
        id = "reasoner",
        title = "Neural Reasoner",
        subtitle = "Step-by-step decomposition & action plan",
        directive = "Decompose the problem into first principles, evaluate hidden constraints, quantify certainty, and recommend concrete next actions."
    ),
    CONSOLIDATOR(
        id = "consolidator",
        title = "Memory Consolidator",
        subtitle = "Extract knowledge graph triples",
        directive = "Synthesize the input and recent memory/conversation context into canonical knowledge triples (subject, predicate, objectValue) plus durable insights."
    ),
    STRATEGIST(
        id = "strategist",
        title = "Strategic Planner",
        subtitle = "Architecture, milestones & risk matrix",
        directive = "Produce an architectural & operational plan covering critical path, trade-offs, mitigation steps, and measurable success metrics."
    ),
    DIAGNOSTICS(
        id = "diagnostics",
        title = "Cognitive Diagnostics",
        subtitle = "Audit gaps, assumptions & blind spots",
        directive = "Critically stress-test the input for unstated assumptions, failure modes, ambiguity, and security/reliability gaps."
    );

    companion object {
        fun fromId(id: String): NeuralBrainMode = entries.find { it.id == id } ?: REASONER
    }
}

data class SuggestedTriple(
    val subject: String,
    val predicate: String,
    val objectValue: String
)

data class NeuralBrainAnalysis(
    val mode: NeuralBrainMode,
    val prompt: String,
    val summary: String,
    val confidence: Int,
    val insights: List<String>,
    val suggestedTriples: List<SuggestedTriple>,
    val modelUsed: String,
    val reasoningSteps: List<String> = emptyList(),
    val risksAndGaps: List<String> = emptyList(),
    val actionPlan: List<String> = emptyList(),
    val ragCitations: List<String> = emptyList()
)

enum class VisionMode(
    val id: String,
    val title: String,
    val instruction: String
) {
    SCENE(
        id = "scene",
        title = "Scene & Object Vision",
        instruction = "Analyze the visual scene thoroughly: identify key objects, layout, context, and actionable observations."
    ),
    OCR(
        id = "ocr",
        title = "OCR & Document Reader",
        instruction = "Transcribe all visible text accurately while preserving structure, headings, numbers, and key takeaways."
    ),
    CODE_UI(
        id = "code_ui",
        title = "Code & UI Inspector",
        instruction = "Inspect the code, terminal output, diagram, or UI screenshot; extract readable code/bugs and propose concrete fixes."
    ),
    OBJECT_ID(
        id = "object_id",
        title = "Hardware & Spec Scanner",
        instruction = "Identify components, labels, symbols, or technical equipment shown and explain what each part does safely."
    );
}

data class CameraVisionResult(
    val mode: VisionMode,
    val prompt: String,
    val analysis: String,
    val modelUsed: String
)

enum class CodeLanguage(val title: String, val extension: String) {
    KOTLIN("Kotlin", "kt"),
    PYTHON("Python", "py"),
    TYPESCRIPT("TypeScript", "ts"),
    SQL("SQL", "sql"),
    BASH("Bash", "sh")
}

enum class CodeCopilotMode(val title: String, val directive: String) {
    GENERATE(
        "Generate",
        "Write clean, production-ready, strongly typed idiomatic code with complete imports, input validation, cancellation-safe concurrency, explicit error handling, and concise complexity notes."
    ),
    ARCHITECT(
        "System Design",
        "Design modular clean-architecture components, interfaces, state machines, data-flow boundaries, and concrete implementation scaffolds with failure-recovery guarantees."
    ),
    DEBUG(
        "Debug & Fix",
        "Perform root-cause analysis for bugs, race conditions, memory leaks, null-safety hazards, and edge-case regressions, then output the hardened corrected implementation."
    ),
    REFACTOR(
        "Refactor",
        "Refactor for strict separation of concerns, immutability, testability, and performance while preserving external contracts and eliminating code smells."
    ),
    TESTS(
        "Unit Tests",
        "Write deterministic, isolated unit tests covering happy paths, boundary conditions, concurrency/cancellation, and malformed input failure modes."
    ),
    AUDIT(
        "Security Audit",
        "Audit for injection, SSRF, secret leakage, unsafe deserialization, auth bypass, and resource exhaustion, then output remediated production code."
    )
}

data class DefaultPluginSpec(
    val pluginKey: String,
    val name: String,
    val description: String,
    val category: String,
    val defaultEnabled: Boolean,
    val systemInstruction: String
)

val defaultBuiltInPlugins = listOf(
    DefaultPluginSpec(
        pluginKey = "calculator",
        name = "Precision Calculator",
        description = "Local deterministic math engine supporting parentheses, powers, and floating-point expressions.",
        category = "Compute",
        defaultEnabled = true,
        systemInstruction = "Prefer exact numeric verification when arithmetic expressions are evaluated."
    ),
    DefaultPluginSpec(
        pluginKey = "utc_clock",
        name = "Chronos UTC & Timezone",
        description = "Instant local and UTC time resolver with zero network latency.",
        category = "System",
        defaultEnabled = true,
        systemInstruction = "Use precise ISO-8601 UTC timestamps when discussing schedules or logs."
    ),
    DefaultPluginSpec(
        pluginKey = "unit_converter",
        name = "Metric & Data Converter",
        description = "Local converter for km/mi, C/F, kg/lb, and MB/GB storage units.",
        category = "Compute",
        defaultEnabled = true,
        systemInstruction = "Provide exact dual-unit equivalents when engineering measurements appear."
    ),
    DefaultPluginSpec(
        pluginKey = "json_inspector",
        name = "JSON & Regex Validator",
        description = "Validates and pretty-prints JSON payloads locally inside the command core.",
        category = "Developer",
        defaultEnabled = true,
        systemInstruction = "Format structured payloads strictly as valid JSON when requested."
    ),
    DefaultPluginSpec(
        pluginKey = "web_grounding",
        name = "Live Internet Grounding",
        description = "Enables HTTPS public web page extraction, Wikipedia/DuckDuckGo lookup, and Gemini Search Grounding.",
        category = "Internet",
        defaultEnabled = true,
        systemInstruction = "Cite retrieved public web URLs clearly and separate live web facts from uncertainty."
    ),
    DefaultPluginSpec(
        pluginKey = "kotlin_architect",
        name = "Kotlin & Compose Architect",
        description = "Injects Android Material 3, StateFlow, and coroutine safety standards into AI replies.",
        category = "Engineering",
        defaultEnabled = false,
        systemInstruction = "When writing Android code, use Kotlin, Jetpack Compose Material 3, StateFlow, and explicit coroutine CancellationException propagation."
    ),
    DefaultPluginSpec(
        pluginKey = "zero_trust_auditor",
        name = "Zero-Trust Security Guard",
        description = "Automatically checks answers for SSRF, hardcoded secrets, and permission compliance.",
        category = "Security",
        defaultEnabled = false,
        systemInstruction = "Highlight security boundaries, input validation, least-privilege permissions, and secret isolation in technical recommendations."
    ),
    DefaultPluginSpec(
        pluginKey = "crypto_hash_uuid",
        name = "Crypto Hash & UUID Core",
        description = "Local deterministic SHA-256 hashing, Base64 encode/decode, and UUID v4 generator.",
        category = "Security",
        defaultEnabled = true,
        systemInstruction = "Use standard cryptographic primitives (SHA-256, CSPRNG UUIDv4) when security identifiers are discussed."
    ),
    DefaultPluginSpec(
        pluginKey = "color_text_metrics",
        name = "Color & Text Analytics",
        description = "Local Hex/RGB color converter and deterministic word, character, and token estimator.",
        category = "Developer",
        defaultEnabled = true,
        systemInstruction = "Provide exact color codes and concise metrics when analyzing text or UI tokens."
    )
)

data class PromptTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val promptPrefix: String
)

val defaultPromptTemplates = listOf(
    PromptTemplate(
        id = "research_analyst",
        title = "RESEARCH ANALYST",
        subtitle = "Structured research and synthesis",
        promptPrefix = "Act as a research analyst. Break down this topic into key findings, evidence, and open questions: "
    ),
    PromptTemplate(
        id = "code_review",
        title = "CODE REVIEW",
        subtitle = "Quality and security review",
        promptPrefix = "Act as a senior software engineer. Review this code for bugs, security issues, and improvements: "
    ),
    PromptTemplate(
        id = "project_planner",
        title = "PROJECT PLANNER",
        subtitle = "Milestones and execution plan",
        promptPrefix = "Create a clear project plan with milestones, dependencies, risks, and next actions for: "
    ),
    PromptTemplate(
        id = "writing_studio",
        title = "WRITING STUDIO",
        subtitle = "Editing and communication",
        promptPrefix = "Rewrite the following text to be clear, concise, and compelling while preserving its meaning: "
    ),
    PromptTemplate(
        id = "web_briefing",
        title = "LIVE WEB BRIEFING",
        subtitle = "Retrieve and summarize an HTTPS resource or topic",
        promptPrefix = "Research the latest public information and summarize key takeaways with sources for: "
    )
)

data class SpecialistDeliverable(
    val agent: AgentRole,
    val status: String,
    val output: String,
    val modelUsed: String = ""
)

data class MultiAgentRunResult(
    val reply: String,
    val modelUsed: String,
    val deliverables: List<SpecialistDeliverable>,
    val completedCount: Int,
    val totalCount: Int
)

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Streaming(
        val partialText: String,
        val searchQueries: List<String> = emptyList(),
        val webSources: List<GroundedWebSource> = emptyList(),
        val partialThoughts: String = ""
    ) : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
