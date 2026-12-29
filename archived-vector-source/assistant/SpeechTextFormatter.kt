package com.naomi.assistant

object SpeechTextFormatter {
    fun toSpeech(raw: String): String {
        var s = raw

        s = s.replace(Regex("""(?m)^\s*```[^\n]*\n?"""), " ")
            .replace("```", " ")
            .replace("`", " ")

        s = Regex("""\\frac\\{([^{}]+)\\}\\{([^{}]+)\\}""").replace(s) {
            "${it.groupValues[1]} divided by ${it.groupValues[2]}"
        }

        s = Regex("""\\sqrt\\{([^{}]+)\\}""").replace(s) {
            "square root of ${it.groupValues[1]}"
        }

        s = Regex("""\\(?:mathrm|text|mathbf|operatorname)\\{([^{}]*)\\}""").replace(s) {
            it.groupValues[1]
        }

        val words = mapOf(
            "\\times" to " times ",
            "\\cdot" to " multiplied by ",
            "\\div" to " divided by ",
            "\\pi" to " pi ",
            "\\alpha" to " alpha ",
            "\\beta" to " beta ",
            "\\theta" to " theta ",
            "\\lambda" to " lambda ",
            "\\mu" to " mu ",
            "\\sigma" to " sigma ",
            "\\Delta" to " delta ",
            "\\pm" to " plus or minus ",
            "\\leq" to " less than or equal to ",
            "\\geq" to " greater than or equal to ",
            "\\neq" to " not equal to ",
            "\\approx" to " approximately ",
            "\\infty" to " infinity "
        )

        for ((symbol, spoken) in words) {
            s = s.replace(symbol, spoken)
        }

        s = s.replace(Regex("""\\[a-zA-Z]+"""), " ")
            .replace("\$", " ")
            .replace("{", " ")
            .replace("}", " ")
            .replace(Regex("""(?m)^\s*#{1,6}\s*"""), "")
            .replace(Regex("""(?m)^\s*[-*+]\s+"""), "")
            .replace(Regex("""[*_~|]"""), " ")

        s = s.replace("×", " times ")
            .replace("÷", " divided by ")
            .replace("±", " plus or minus ")
            .replace("≤", " less than or equal to ")
            .replace("≥", " greater than or equal to ")
            .replace("≠", " not equal to ")
            .replace("≈", " approximately ")
            .replace("²", " squared ")
            .replace("³", " cubed ")
            .replace("∞", " infinity ")
            .replace("→", " leads to ")

        s = s.replace(
            Regex("""(?i)\b\d+\s*marks?\b"""), " "
        )

        return s.replace(Regex("""\s+"""), " ")
            .replace(Regex("""\s+([,.!?;:])"""), "$1")
            .trim()
    }
}
