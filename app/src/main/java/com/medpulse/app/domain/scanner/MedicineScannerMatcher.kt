package com.medpulse.app.domain.scanner

import com.medpulse.app.data.encyclopedia.MedicineEncyclopedia
import com.medpulse.app.domain.model.MedicineInfo

data class OcrLineInfo(
    val text: String,
    val heightPx: Int = 0
)

data class ExtractedCompositionItem(
    val ingredient: String,
    val strength: String?
)

data class PrescriptionScheduleHint(
    val frequencyCode: String? = null,
    val humanSchedule: String? = null,
    val foodTimingText: String? = null,
    val durationText: String? = null
) {
    fun formatSummary(): String = listOfNotNull(
        humanSchedule,
        foodTimingText,
        durationText
    ).distinct().joinToString(" • ")
}

data class MatchedMedicineCandidate(
    val medicine: MedicineInfo,
    val score: Int,
    val matchedTerm: String,
    val confidencePercent: Int = score.coerceIn(60, 100),
    val lineDosage: String? = null,
    val scheduleHint: PrescriptionScheduleHint? = null
)

data class PackagingDetails(
    val expiryDate: String? = null,
    val mfgDate: String? = null,
    val batchNumber: String? = null,
    val manufacturer: String? = null,
    val prescriptionLabelOnBox: String? = null,
    val mrp: String? = null
) {
    fun hasAnyDetails(): Boolean = listOfNotNull(
        expiryDate, mfgDate, batchNumber, manufacturer, prescriptionLabelOnBox, mrp
    ).isNotEmpty()
}

data class ScanAnalysisResult(
    val rawText: String,
    val matches: List<MatchedMedicineCandidate>,
    val detectedDosage: String?,
    val suggestedCustomName: String?,
    val extractedCompositions: List<ExtractedCompositionItem> = emptyList(),
    val overallScheduleHint: PrescriptionScheduleHint? = null,
    val isLikelyPrescription: Boolean = false,
    val packagingDetails: PackagingDetails = PackagingDetails()
) {
    val isConfidentMatch: Boolean
        get() = matches.isNotEmpty() && matches.first().confidencePercent >= CONFIDENT_MATCH_THRESHOLD

    val confidentMatches: List<MatchedMedicineCandidate>
        get() = matches.filter { it.confidencePercent >= CONFIDENT_MATCH_THRESHOLD }

    val uncertainMatches: List<MatchedMedicineCandidate>
        get() = matches.filter { it.confidencePercent < CONFIDENT_MATCH_THRESHOLD }

    companion object {
        const val CONFIDENT_MATCH_THRESHOLD = 85
    }
}

object MedicineScannerMatcher {

    const val MEDICAL_SAFETY_INSTRUCTION =
        "AI-powered recognition is for informational reference only. Never recommend or take a dosage without consulting a qualified doctor or pharmacist."

    private val dosageRegex = Regex(
        pattern = """\b(\d+(?:\.\d+)?)\s*(mg|mcg|g|ml|iu|%)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val compositionLineRegex = Regex(
        pattern = """([A-Za-z][A-Za-z\s+/()-]{2,36}?)\s+(?:(?:I\.?P\.?|B\.?P\.?|U\.?S\.?P\.?|Eq\.?\s*to|Sodium|Hydrochloride|HCl|Potassium|Magnesium|Sulfate|Maleate|Mesylate|Tartrate|Phosphate|Fumarate)\s+)*(\d+(?:\.\d+)?\s*(?:mg|mcg|g|ml|iu|%))\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val numericScheduleRegex = Regex("""\b([01](?:\s*-\s*[01]){2,3})\b""")
    private val durationRegex = Regex(
        """\b(?:for|x)\s*(\d+\s*(?:days?|weeks?|wks?|months?))\b|\b(\d+\s*(?:days?|weeks?))\b""",
        RegexOption.IGNORE_CASE
    )

    private val nonSpecificClassTags = setOf(
        "ppi", "nsaid", "salicylate", "penicillin", "macrolide",
        "corticosteroid", "azole antifungal", "multivitamin", "zinc", "vitamin b12"
    )

    private val boilerplateWords = setOf(
        "tablet", "tablets", "tab", "capsule", "capsules", "cap", "syrup", "syp",
        "ip", "bp", "usp", "rx", "only", "mfg", "exp", "batch", "lot", "mrp",
        "store", "keep", "out", "reach", "children", "schedule", "warning",
        "composition", "each", "film", "coated", "uncoated", "sugar", "hard",
        "gelatin", "contains", "oral", "take", "daily", "dosage", "india",
        "ltd", "pharma", "pvt", "use", "before", "expiry", "date", "price",
        "inclusive", "taxes", "blister", "strip", "dispersible", "extended",
        "release", "sustained", "prescribed", "physician", "moisture", "protect",
        "light", "cool", "dry", "place", "manufactured", "marketed", "lic",
        "no", "not", "sold", "retail", "prescription", "drug", "caution",
        "equivalent", "eq", "colour", "color", "approved", "excipients", "qs"
    )

    fun analyzeText(rawOcrText: String): ScanAnalysisResult {
        val lines = rawOcrText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { OcrLineInfo(text = it, heightPx = 0) }
        return analyzeLines(lines, rawOcrText)
    }

    fun analyzeLines(
        lines: List<OcrLineInfo>,
        fullRawText: String = lines.joinToString("\n") { it.text }
    ): ScanAnalysisResult {
        val normalizedLines = lines.mapNotNull { line ->
            val t = line.text.trim()
            if (t.isEmpty()) null else line.copy(text = t)
        }
        val cleaned = fullRawText.trim().ifEmpty {
            normalizedLines.joinToString("\n") { it.text }
        }
        if (cleaned.isEmpty()) {
            return ScanAnalysisResult(
                rawText = "",
                matches = emptyList(),
                detectedDosage = null,
                suggestedCustomName = null
            )
        }

        val lower = cleaned.lowercase()
        val lowerOcrClean = normalizeOcrText(lower)
        val compactAll = compactAlphaNum(lower)
        val compactAllOcr = compactAlphaNum(lowerOcrClean)
        val tokens = (lower + "\n" + lowerOcrClean)
            .split(Regex("[\\s,.;:/()\\n\\r-]+"))
            .map { it.trim() }
            .filter { it.length >= 3 }
            .distinct()

        val maxLineHeight = normalizedLines.maxOfOrNull { it.heightPx } ?: 0
        val prominentText = if (maxLineHeight > 0) {
            normalizedLines
                .filter { it.heightPx >= (maxLineHeight * 0.68f).toInt() }
                .joinToString(" ") { it.text.lowercase() }
        } else {
            ""
        }
        val prominentOcr = normalizeOcrText(prominentText)

        val candidates = mutableListOf<MatchedMedicineCandidate>()

        for (med in MedicineEncyclopedia.allMedicines) {
            var bestScore = 0
            var matchedTerm = ""
            var matchedComboBrand = false
            var matchedIngredientCount = 0

            val genericVariants = med.genericName
                .split("(", ")", "/", "+")
                .map { it.trim().lowercase() }
                .filter { it.length >= 4 }

            for (variant in genericVariants) {
                val variantOcr = normalizeOcrText(variant)
                val compactVariant = compactAlphaNum(variant)
                when {
                    containsWordOrPhrase(lower, variant) -> {
                        if (100 > bestScore) {
                            bestScore = 100
                            matchedTerm = variant
                        }
                    }
                    containsWordOrPhrase(lowerOcrClean, variantOcr) -> {
                        if (91 > bestScore) {
                            bestScore = 91
                            matchedTerm = variant
                        }
                    }
                    compactVariant.length >= 5 &&
                        (compactAll.contains(compactVariant) || compactAllOcr.contains(compactAlphaNum(variantOcr))) -> {
                        if (87 > bestScore) {
                            bestScore = 87
                            matchedTerm = variant
                        }
                    }
                }
            }

            for (brand in med.brandExamples) {
                val brandLower = brand.substringBefore("(").trim().lowercase()
                val brandOcr = normalizeOcrText(brandLower)
                val compactBrand = compactAlphaNum(brandLower)
                val isComboBrand = med.genericName.contains("+") || brandLower.contains("-") || brandLower.contains(" ")

                when {
                    brandLower.length >= 3 && containsWordOrPrefix(lower, brandLower) -> {
                        val score = if (isComboBrand) 98 else 96
                        if (score > bestScore || (score == bestScore && brand.length > matchedTerm.length)) {
                            bestScore = score
                            matchedTerm = brand
                        }
                        if (med.genericName.contains("+")) matchedComboBrand = true
                    }
                    brandOcr.length >= 3 && containsWordOrPrefix(lowerOcrClean, brandOcr) -> {
                        val score = 90
                        if (score > bestScore || (score == bestScore && brand.length > matchedTerm.length)) {
                            bestScore = score
                            matchedTerm = brand
                        }
                        if (med.genericName.contains("+")) matchedComboBrand = true
                    }
                    compactBrand.length >= 4 &&
                        (compactAll.contains(compactBrand) || compactAllOcr.contains(compactAlphaNum(brandOcr))) -> {
                        val score = 86
                        if (score > bestScore || (score == bestScore && brand.length > matchedTerm.length)) {
                            bestScore = score
                            matchedTerm = brand
                        }
                        if (med.genericName.contains("+")) matchedComboBrand = true
                    }
                }
            }

            for (ing in med.activeIngredients) {
                val ingLower = ing.lowercase().trim()
                if (ingLower in nonSpecificClassTags) continue
                val ingOcr = normalizeOcrText(ingLower)
                val compactIng = compactAlphaNum(ingLower)

                val matchedThisIng = when {
                    ingLower.length >= 4 && containsWordOrPhrase(lower, ingLower) -> {
                        if (92 > bestScore) {
                            bestScore = 92
                            matchedTerm = ing
                        }
                        true
                    }
                    ingOcr.length >= 4 && containsWordOrPhrase(lowerOcrClean, ingOcr) -> {
                        if (86 > bestScore) {
                            bestScore = 86
                            matchedTerm = ing
                        }
                        true
                    }
                    compactIng.length >= 5 &&
                        (compactAll.contains(compactIng) || compactAllOcr.contains(compactAlphaNum(ingOcr))) -> {
                        if (82 > bestScore) {
                            bestScore = 82
                            matchedTerm = ing
                        }
                        true
                    }
                    else -> false
                }
                if (matchedThisIng) matchedIngredientCount++
            }

            // Fuzzy token matching for bent/glared foil blister strips & noisy prescriptions
            if (bestScore == 0) {
                val searchableRefs = (genericVariants +
                    med.brandExamples.map { it.substringBefore("(").trim().lowercase() } +
                    med.activeIngredients.map { it.lowercase() }.filter { it !in nonSpecificClassTags })
                    .flatMap { listOf(it) + it.split(" ", "-", "/") }
                    .map { compactAlphaNum(normalizeOcrText(it)) }
                    .filter { it.length >= 5 && it !in boilerplateWords }
                    .distinct()

                outer@ for (token in tokens) {
                    val cToken = compactAlphaNum(normalizeOcrText(token))
                    if (cToken.length < 4 || token.lowercase() in boilerplateWords || cToken in boilerplateWords) continue
                    for (ref in searchableRefs) {
                        val maxAllowedEdits = if (ref.length >= 7 && cToken.length >= 6) 2 else 1
                        if (maxAllowedEdits == 2 && cToken.first() != ref.first() && cToken.last() != ref.last()) {
                            continue
                        }
                        if (isWithinEdits(cToken, ref, maxAllowedEdits)) {
                            bestScore = if (maxAllowedEdits == 1) 76 else 70
                            matchedTerm = token
                            break@outer
                        }
                    }
                }
            }

            if (bestScore > 0) {
                // Adjust score for combination boxes vs single-salt tablets so "Dolo 650" ranks Paracetamol #1
                val isComboEntry = med.genericName.contains("+")
                if (isComboEntry) {
                    if (matchedComboBrand || matchedIngredientCount >= 2) {
                        bestScore += 12
                    } else if (matchedIngredientCount == 1 && bestScore <= 92) {
                        bestScore -= 18
                    }
                } else if (matchedIngredientCount >= 1 && containsWordOrPrefix(lower, med.genericName.substringBefore(" (").lowercase())) {
                    bestScore += 4
                }

                // Bonus when the matched brand/generic is in the largest printed font on a box/strip
                val termLower = matchedTerm.lowercase()
                val termOcr = normalizeOcrText(termLower)
                if (prominentText.isNotBlank() && termLower.length >= 3 &&
                    (prominentText.contains(termLower) || prominentOcr.contains(termOcr))
                ) {
                    bestScore += 6
                }

                val matchedLineIdx = findMatchingLineIndex(normalizedLines, matchedTerm, med)
                val primaryLine = normalizedLines.getOrNull(matchedLineIdx)?.text.orEmpty()
                val continuationContext = buildLineNeighborhood(normalizedLines, matchedLineIdx)
                val lineDosage = extractDosage(primaryLine)
                    ?: extractStrengthFromBrandName(matchedTerm)
                    ?: extractDosage(continuationContext)
                    ?: extractDosage(cleaned)
                val lineSchedule = extractScheduleHint(primaryLine)
                    ?: extractScheduleHint(continuationContext)

                val confidence = when {
                    bestScore >= 102 -> 99
                    bestScore >= 94 -> 96
                    bestScore >= 86 -> 91
                    bestScore >= 78 -> 84
                    else -> 76
                }

                candidates.add(
                    MatchedMedicineCandidate(
                        medicine = med,
                        score = bestScore,
                        matchedTerm = matchedTerm,
                        confidencePercent = confidence,
                        lineDosage = lineDosage,
                        scheduleHint = lineSchedule
                    )
                )
            }
        }

        val sortedMatches = candidates.sortedByDescending { it.score }
        val detectedDosage = sortedMatches.firstOrNull()?.lineDosage ?: extractDosage(cleaned)
        val suggestedCustomName = extractProminentBoxTitle(normalizedLines, cleaned)
        val extractedCompositions = extractCompositions(cleaned)
        val overallScheduleHint = extractScheduleHint(cleaned)
        val isLikelyPrescription = detectPrescriptionContext(cleaned, sortedMatches.size)
        val packagingDetails = extractPackagingDetails(cleaned)

        return ScanAnalysisResult(
            rawText = cleaned,
            matches = sortedMatches,
            detectedDosage = detectedDosage,
            suggestedCustomName = suggestedCustomName,
            extractedCompositions = extractedCompositions,
            overallScheduleHint = overallScheduleHint,
            isLikelyPrescription = isLikelyPrescription,
            packagingDetails = packagingDetails
        )
    }

    fun extractPackagingDetails(rawText: String): PackagingDetails {
        if (rawText.isBlank()) return PackagingDetails()

        val expRegex = Regex(
            """(?:EXP(?:IRY)?(?:\s*(?:DT|DATE))?|USE\s+BEFORE|BEST\s+BEFORE)[\s.:/-]*([A-Za-z]{3,9}[\s./-]*(?:20)?\d{2}|(?:0?[1-9]|1[0-2])[\s./-]+(?:20)?\d{2,4})""",
            RegexOption.IGNORE_CASE
        )
        val mfgDateRegex = Regex(
            """M(?:FG|FD)(?:\s*(?:DT|DATE))?[\s.:/-]*([A-Za-z]{3,9}[\s./-]*(?:20)?\d{2}|(?:0?[1-9]|1[0-2])[\s./-]+(?:20)?\d{2,4})""",
            RegexOption.IGNORE_CASE
        )
        val batchRegex = Regex(
            """(?:BATCH(?:\s*NO\.?)?|B\.?\s*NO\.?|LOT(?:\s*NO\.?)?)[\s.:/-]*([A-Za-z0-9-]{3,16})""",
            RegexOption.IGNORE_CASE
        )
        val mrpRegex = Regex(
            """M\.?R\.?P\.?[\s.:/-]*(?:RS\.?|₹|INR)?\s*(\d+(?:\.\d{1,2})?)""",
            RegexOption.IGNORE_CASE
        )
        val rxBoxRegex = Regex(
            """(?:SCHEDULE\s+H1?\b(?:\s+PRESCRIPTION\s+DRUG)?|RX\s+ONLY\b|NOT\s+TO\s+BE\s+SOLD\s+BY\s+RETAIL\s+WITHOUT\s+(?:THE\s+)?PRESCRIPTION)""",
            RegexOption.IGNORE_CASE
        )
        val mfgCompanyRegex = Regex(
            """(?:Manufactured|Mfg\.?|Marketed|Mkt\.?)\s*(?:in\s+[A-Za-z]+\s*)?(?:by)[:\s-]*(.+)""",
            RegexOption.IGNORE_CASE
        )

        val expiryDate = expRegex.find(rawText)?.groupValues?.get(1)?.trim()
        val mfgDate = mfgDateRegex.find(rawText)?.groupValues?.get(1)?.trim()
        val batchNumber = batchRegex.find(rawText)?.groupValues?.get(1)?.trim()
        val mrp = mrpRegex.find(rawText)?.groupValues?.get(1)?.trim()?.let { "₹$it" }
        val rxLabel = rxBoxRegex.find(rawText)?.value?.trim()

        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var manufacturer: String? = null
        for ((idx, line) in lines.withIndex()) {
            val match = mfgCompanyRegex.find(line)
            if (match != null) {
                val tail = match.groupValues[1].trim(' ', ':', '-', '.')
                manufacturer = if (tail.length >= 3) {
                    tail.take(64)
                } else {
                    lines.getOrNull(idx + 1)?.take(64)
                }
                if (!manufacturer.isNullOrBlank()) break
            }
        }
        if (manufacturer == null) {
            val knownCompanies = listOf(
                "Micro Labs", "Cipla", "Sun Pharma", "Dr. Reddy", "Abbott",
                "GlaxoSmithKline", "GSK", "Mankind", "Lupin", "Alkem",
                "Torrent", "Zydus", "Aristo", "Glenmark", "Pfizer", "Sanofi",
                "Novartis", "Ipca", "Intas", "Macleods"
            )
            manufacturer = lines.firstOrNull { line ->
                knownCompanies.any { co -> line.contains(co, ignoreCase = true) }
            }?.take(64)
        }

        return PackagingDetails(
            expiryDate = expiryDate,
            mfgDate = mfgDate,
            batchNumber = batchNumber,
            manufacturer = manufacturer,
            prescriptionLabelOnBox = rxLabel,
            mrp = mrp
        )
    }

    fun extractDosage(text: String): String? {
        val match = dosageRegex.find(text) ?: return null
        return formatStrength(match.groupValues[1], match.groupValues[2])
    }

    fun extractScheduleHint(text: String): PrescriptionScheduleHint? {
        if (text.isBlank()) return null
        val lower = text.lowercase()

        var freqCode: String? = null
        var humanSchedule: String? = null

        val gridMatch = numericScheduleRegex.find(lower)
        if (gridMatch != null) {
            val cleanGrid = gridMatch.groupValues[1].replace(" ", "")
            freqCode = cleanGrid
            humanSchedule = when (cleanGrid) {
                "1-0-1" -> "Twice daily (Morning & Night)"
                "1-1-1" -> "3 times daily (Morning, Afternoon & Night)"
                "1-0-0" -> "Once daily (Morning)"
                "0-0-1" -> "Once daily (Night)"
                "0-1-0" -> "Once daily (Afternoon)"
                "1-1-1-1" -> "4 times daily"
                else -> "Schedule $cleanGrid"
            }
        } else {
            val codeChecks: List<Pair<Regex, Pair<String, String>>> = listOf(
                Regex("""\b(BD|BID)\b""", RegexOption.IGNORE_CASE) to ("BD" to "Twice daily"),
                Regex("""\b(TDS|TID)\b""", RegexOption.IGNORE_CASE) to ("TDS" to "Three times daily"),
                Regex("""\bQID\b""", RegexOption.IGNORE_CASE) to ("QID" to "Four times daily"),
                Regex("""\b(OD|QD)\b""", RegexOption.IGNORE_CASE) to ("OD" to "Once daily"),
                Regex("""\b(HS|QHS)\b""", RegexOption.IGNORE_CASE) to ("HS" to "At bedtime"),
                Regex("""\b(SOS|PRN)\b""", RegexOption.IGNORE_CASE) to ("SOS" to "When needed (SOS)"),
                Regex("""\bSTAT\b""", RegexOption.IGNORE_CASE) to ("STAT" to "Immediate single dose"),
                Regex("""\bevery\s+(\d+)\s*(?:hours?|hrs?)\b""", RegexOption.IGNORE_CASE) to ("Q_H" to "")
            )
            for ((regex, pair) in codeChecks) {
                val found = regex.find(text)
                if (found != null) {
                    freqCode = if (pair.first == "Q_H") "Every ${found.groupValues[1]}h" else pair.first
                    humanSchedule = if (pair.first == "Q_H") {
                        "Every ${found.groupValues[1]} hours"
                    } else {
                        pair.second
                    }
                    break
                }
            }
            if (humanSchedule == null) {
                when {
                    lower.contains("twice daily") || lower.contains("2 times") -> humanSchedule = "Twice daily"
                    lower.contains("thrice daily") || lower.contains("three times") || lower.contains("3 times") ->
                        humanSchedule = "Three times daily"
                    lower.contains("once daily") || lower.contains("1 time daily") -> humanSchedule = "Once daily"
                    lower.contains("at bedtime") || lower.contains("at night") -> humanSchedule = "At bedtime"
                }
            }
        }

        val foodTimingText = when {
            lower.contains("empty stomach") -> "Empty stomach (before breakfast)"
            Regex("""\b(before food|before meal|before breakfast|a\.?c\.?|b/f)\b""").containsMatchIn(lower) ->
                "Before food"
            Regex("""\b(after food|after meal|after breakfast|after dinner|p\.?c\.?|a/f)\b""").containsMatchIn(lower) ->
                "After food"
            Regex("""\b(with food|with meal)\b""").containsMatchIn(lower) -> "With food"
            else -> null
        }

        val durMatch = durationRegex.find(text)
        val durationText = durMatch?.let { m ->
            val raw = m.groupValues[1].ifBlank { m.groupValues[2] }.trim()
            if (raw.isNotBlank()) "for $raw" else null
        }

        if (freqCode == null && humanSchedule == null && foodTimingText == null && durationText == null) {
            return null
        }
        return PrescriptionScheduleHint(
            frequencyCode = freqCode,
            humanSchedule = humanSchedule,
            foodTimingText = foodTimingText,
            durationText = durationText
        )
    }

    fun extractCompositions(text: String): List<ExtractedCompositionItem> {
        val items = mutableListOf<ExtractedCompositionItem>()
        val seen = mutableSetOf<String>()

        for (line in text.lines()) {
            val cleanedLine = line.trim()
            if (cleanedLine.length < 5) continue
            for (match in compositionLineRegex.findAll(cleanedLine)) {
                var rawIng = match.groupValues[1]
                    .replace(Regex("""^(each|contains|composition|tablet|capsule|film|coated|uncoated|hard|gelatin|ip|bp|usp|eq|to|\d+\.?)\b[:\s-]*""", RegexOption.IGNORE_CASE), "")
                    .trim(' ', ':', '-', '+', ',', '.', '(', ')')
                // Strip leading boilerplate phrases like "Each film coated tablet contains "
                rawIng = rawIng.substringAfter("contains ", rawIng)
                    .substringAfter(":", rawIng)
                    .trim(' ', '-', '+')
                val strengthParts = dosageRegex.find(match.groupValues[2])
                val formattedStrength = if (strengthParts != null) {
                    formatStrength(strengthParts.groupValues[1], strengthParts.groupValues[2])
                } else {
                    match.groupValues[2].trim()
                }
                val words = rawIng.split(Regex("\\s+")).filter { it.isNotBlank() }
                val cleanWords = words.dropWhile { it.lowercase() in boilerplateWords }
                val finalIng = cleanWords.joinToString(" ").trim()
                val key = "${finalIng.lowercase()}|$formattedStrength"
                if (finalIng.length >= 3 &&
                    finalIng.any(Char::isLetter) &&
                    finalIng.lowercase() !in boilerplateWords &&
                    seen.add(key)
                ) {
                    items.add(ExtractedCompositionItem(ingredient = finalIng, strength = formattedStrength))
                }
            }
        }
        return items.take(6)
    }

    private fun detectPrescriptionContext(rawText: String, matchCount: Int): Boolean {
        if (matchCount >= 2) return true
        val lower = rawText.lowercase()
        val rxMarkers = listOf(
            Regex("""\brx\b"""),
            Regex("""\b(tab|cap|syp|inj)\.?\s+[a-z]"""),
            numericScheduleRegex,
            Regex("""\b(od|bd|bid|tds|tid|qid|hs|sos|prn)\b"""),
            Regex("""\b(dr\.|doctor|patient|diagnosis|prescription|after food|before food|days)\b""")
        )
        return rxMarkers.count { it.containsMatchIn(lower) } >= 2
    }

    private fun findMatchingLineIndex(
        lines: List<OcrLineInfo>,
        matchedTerm: String,
        med: MedicineInfo
    ): Int {
        if (lines.isEmpty()) return -1
        val probes = (listOf(matchedTerm) + med.brandExamples + med.activeIngredients + med.genericName.split("(", ")", "/", "+"))
            .map { it.substringBefore("(").trim().lowercase() }
            .filter { it.length >= 3 }

        for ((idx, line) in lines.withIndex()) {
            val l = line.text.lowercase()
            val lOcr = normalizeOcrText(l)
            if (probes.any { p -> l.contains(p) || lOcr.contains(normalizeOcrText(p)) }) {
                return idx
            }
        }
        return -1
    }

    private fun buildLineNeighborhood(lines: List<OcrLineInfo>, lineIdx: Int): String {
        if (lineIdx !in lines.indices) return ""
        val current = lines[lineIdx].text
        val next = lines.getOrNull(lineIdx + 1)?.text.orEmpty()
        // Never bleed a separate numbered/Tab./Cap. prescription line into this line's schedule
        val looksLikeNewRxEntry = Regex("""^\s*(?:\d+\.|rx\b|(?:tab|cap|syp|inj)\.?\s+)""", RegexOption.IGNORE_CASE)
            .containsMatchIn(next)
        return if (looksLikeNewRxEntry) current else "$current $next".trim()
    }

    private fun extractStrengthFromBrandName(term: String): String? {
        val m = Regex("""\b(\d{2,4})\b""").find(term) ?: return null
        val n = m.groupValues[1].toIntOrNull() ?: return null
        return if (n in 1..2000) "$n mg" else null
    }

    private fun formatStrength(number: String, unitRaw: String): String {
        val unit = when (unitRaw.lowercase()) {
            "iu" -> "IU"
            "ml" -> "mL"
            else -> unitRaw.lowercase()
        }
        return "$number $unit"
    }

    private fun extractProminentBoxTitle(lines: List<OcrLineInfo>, rawText: String): String? {
        val candidateLines = lines
            .filter { line ->
                val t = line.text.trim()
                val words = t.lowercase().split(Regex("[\\s,.;:/()-]+")).filter { it.isNotBlank() }
                val hasLetters = t.any { it.isLetter() }
                val nonBoilerplateCount = words.count { w ->
                    w.length >= 2 && w !in boilerplateWords && !w.all(Char::isDigit)
                }
                t.length in 3..48 && hasLetters && nonBoilerplateCount > 0 && !t.contains("www.")
            }

        val prioritized = if (candidateLines.any { it.heightPx > 0 }) {
            candidateLines.sortedByDescending { it.heightPx }
        } else {
            candidateLines
        }

        return prioritized.firstOrNull()?.text ?: run {
            rawText.lines().map { it.trim() }.firstOrNull { it.length in 3..45 && it.any(Char::isLetter) }
        }
    }

    private fun normalizeOcrText(input: String): String {
        // Normalize digit/glyph confusions inside alphabetic words while keeping pure numeric strengths intact
        return input.split(Regex("(?<=\\s)|(?=\\s)|(?<=[^a-z0-9])|(?=[^a-z0-9])"))
            .joinToString("") { token ->
                val hasLetter = token.any { it in 'a'..'z' }
                if (!hasLetter) {
                    token
                } else {
                    token
                        .replace('0', 'o')
                        .replace('1', 'l')
                        .replace('5', 's')
                        .replace('8', 'b')
                        .replace("rn", "m")
                        .replace("vv", "w")
                }
            }
    }

    private fun containsWordOrPhrase(haystack: String, needle: String): Boolean {
        if (needle.isEmpty()) return false
        return if (needle.length >= 6) {
            haystack.contains(needle)
        } else {
            containsWordOrPrefix(haystack, needle)
        }
    }

    private fun containsWordOrPrefix(haystack: String, needle: String): Boolean {
        if (needle.isEmpty()) return false
        if (needle.length >= 6) return haystack.contains(needle)
        val escaped = Regex.escape(needle)
        return Regex("""(?<![a-z0-9])$escaped(?![a-z0-9])""").containsMatchIn(haystack)
    }

    private fun compactAlphaNum(s: String): String =
        s.replace(Regex("[^a-z0-9]"), "")

    private fun isWithinEdits(a: String, b: String, maxEdits: Int): Boolean {
        if (a == b) return true
        val lenDiff = kotlin.math.abs(a.length - b.length)
        if (lenDiff > maxEdits) return false
        if (maxEdits == 1) {
            return isWithinOneEdit(a, b)
        }
        // Full bounded Levenshtein for up to 2 edits
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            var rowMin = dp[0]
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + cost)
                prev = temp
                if (dp[j] < rowMin) rowMin = dp[j]
            }
            if (rowMin > maxEdits) return false
        }
        return dp[b.length] <= maxEdits
    }

    private fun isWithinOneEdit(a: String, b: String): Boolean {
        if (a == b) return true
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0
        var j = 0
        var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) {
                i++
                j++
            } else {
                edits++
                if (edits > 1) return false
                when {
                    a.length > b.length -> i++
                    b.length > a.length -> j++
                    else -> {
                        i++
                        j++
                    }
                }
            }
        }
        if (i < a.length || j < b.length) edits++
        return edits <= 1
    }
}
