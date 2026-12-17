from dataclasses import dataclass
import re

from locator_common import LocatorError


@dataclass(frozen=True)
class LanguageDetection:
    language: str
    confidence: float
    script: str
    code_switching: bool = False
    dialect_hint: str | None = None


_HINGLISH_MARKERS = {
    "aaya", "aa", "aao", "andar", "baahar", "bahar", "bhaiya", "bhai", "chacha",
    "darwaza", "de", "dijiye", "ghar", "hu", "hoon", "hai", "hain", "idhar",
    "jao", "kahan", "kidhar", "khada", "kholo", "kripya", "main", "mein", "milega",
    "neeche", "niche", "pahunch", "pahunche", "pahuncha", "pe", "par", "raha",
    "ruko", "rukna", "saamne", "samne", "sidha", "seedha", "upar", "wala", "wale",
}

_TANGLISH_MARKERS = {
    "anna", "annachi", "enga", "eppo", "inga", "iruken", "irukken", "kitta",
    "konjam", "maadi", "munnadi", "pakkathula", "podunga", "sollunga", "thambi",
    "ullae", "ulle", "vaanga", "vanga", "vanthuten", "vandhuten", "vandhen",
    "veedu", "veliya", "waitpannunga",
}

_MARATHI_DEVANAGARI_HINTS = {"आहे", "मी", "येथे", "वर", "खाली", "दरवाजा", "कृपया", "थांबा", "कुठे"}


def normalize_language_code(code: str) -> str:
    cleaned = code.strip().lower().split("-")[0].split("_")[0]
    return cleaned


def validate_supported_language(code: str, supported_languages: tuple[str, ...]) -> str:
    normalized = normalize_language_code(code)
    if normalized not in supported_languages:
        raise LocatorError.bad_request(
            "UNSUPPORTED_LANGUAGE",
            f"Language '{code}' is not supported. Supported languages: {', '.join(supported_languages)}",
        )
    return normalized


def detect_script_and_language(text: str) -> LanguageDetection:
    devanagari = 0
    tamil = 0
    telugu = 0
    kannada = 0
    latin = 0

    for ch in text:
        code = ord(ch)
        if 0x0900 <= code <= 0x097F:
            devanagari += 1
        elif 0x0B80 <= code <= 0x0BFF:
            tamil += 1
        elif 0x0C00 <= code <= 0x0C7F:
            telugu += 1
        elif 0x0C80 <= code <= 0x0CFF:
            kannada += 1
        elif ("a" <= ch.lower() <= "z"):
            latin += 1

    counts = {
        "devanagari": devanagari,
        "tamil": tamil,
        "telugu": telugu,
        "kannada": kannada,
        "latin": latin,
    }
    dominant_script = max(counts, key=lambda key: counts[key])
    total = sum(counts.values())
    if total == 0:
        return LanguageDetection(language="en", confidence=0.5, script="unknown")

    if dominant_script == "tamil":
        return LanguageDetection(
            language="ta",
            confidence=round(min(0.99, 0.75 + 0.24 * (tamil / total)), 2),
            script="Tamil",
            code_switching=latin > 0,
        )
    if dominant_script == "telugu":
        return LanguageDetection(
            language="te",
            confidence=round(min(0.99, 0.75 + 0.24 * (telugu / total)), 2),
            script="Telugu",
            code_switching=latin > 0,
        )
    if dominant_script == "kannada":
        return LanguageDetection(
            language="kn",
            confidence=round(min(0.99, 0.75 + 0.24 * (kannada / total)), 2),
            script="Kannada",
            code_switching=latin > 0,
        )
    if dominant_script == "devanagari":
        devanagari_tokens = set(re.findall(r"[\u0900-\u097F]+", text))
        is_marathi = bool(devanagari_tokens & _MARATHI_DEVANAGARI_HINTS)
        return LanguageDetection(
            language="mr" if is_marathi else "hi",
            confidence=round(min(0.99, 0.75 + 0.24 * (devanagari / total)), 2),
            script="Devanagari",
            code_switching=latin > 0,
        )

    tokens = set(re.findall(r"[a-zA-Z]+", text.lower()))
    hinglish_hits = tokens & _HINGLISH_MARKERS
    tanglish_hits = tokens & _TANGLISH_MARKERS

    if len(hinglish_hits) >= 2 or (len(hinglish_hits) == 1 and len(tokens) <= 6 and not tanglish_hits):
        return LanguageDetection(
            language="hi",
            confidence=0.84,
            script="Latin",
            code_switching=True,
            dialect_hint="hinglish",
        )
    if len(tanglish_hits) >= 2 or (len(tanglish_hits) == 1 and len(tokens) <= 6):
        return LanguageDetection(
            language="ta",
            confidence=0.84,
            script="Latin",
            code_switching=True,
            dialect_hint="tanglish",
        )

    return LanguageDetection(
        language="en",
        confidence=round(min(0.99, 0.70 + 0.29 * (latin / total)), 2),
        script="Latin",
        code_switching=False,
    )
