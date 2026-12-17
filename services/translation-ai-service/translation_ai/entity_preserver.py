from dataclasses import dataclass
import re

from locator_common import LocatorError


@dataclass(frozen=True)
class ProtectedText:
    masked_text: str
    placeholders: list[tuple[str, str]]
    protected_entities: list[str]


_ENTITY_PATTERNS: tuple[re.Pattern[str], ...] = (
    # Gates & named gates (e.g., Gate 3, Gate #3, Gate No. 12A, North Gate, Main Gate)
    re.compile(r"\b(?:Gate(?:\s+No\.?)?\s*#?\s*[A-Za-z0-9-]+|(?:North|South|East|West|Main|Rear|Service)\s+Gate(?:\s+#?\s*[A-Za-z0-9-]+)?)\b", re.IGNORECASE),
    # Towers, blocks, wings (e.g., Tower B, Tower C2, Block A, Wing 4)
    re.compile(r"\b(?:Tower|Block|Wing|Phase)\s+#?[A-Za-z0-9-]+\b", re.IGNORECASE),
    # Flat / apartment / unit numbers (e.g., Flat 402, Apt No. 12B, Unit 304)
    re.compile(r"\b(?:Flat|Apt|Apartment|Unit|Room)(?:\s+No\.?)?\s*#?\s*[A-Za-z0-9-]+\b", re.IGNORECASE),
    # OTP / PIN codes (e.g., OTP 4821, PIN 1234)
    re.compile(r"\b(?:OTP|PIN)\s*[:#-]?\s*\d{4,6}\b", re.IGNORECASE),
    # Floor & ordinal floor instructions (e.g., 2nd floor, 3rd Floor, Floor 4, Ground Floor)
    re.compile(r"\b(?:\d+(?:st|nd|rd|th)\s+Floor|Floor\s+\d+|Ground\s+Floor)\b", re.IGNORECASE),
    # Numeric distances / measurements / durations (e.g., 50m, 200 meters, 5 mins, 1.5 km)
    re.compile(r"\b\d+(?:\.\d+)?\s*(?:m|meters|metres|km|ft|feet|mins|minutes|sec)\b", re.IGNORECASE),
    # Multi-word landmarks, complexes, roads, pillars, sectors (e.g., Green Residency, Majestic Central, 100 Feet Road, Sector 14)
    re.compile(
        r"\b(?:\d+\s+Feet\s+(?:Road|Rd)|Sector\s+\d+[A-Za-z]?|Metro\s+Pillar\s+\d+|"
        r"NH-\d+|"
        r"(?:[A-Z][a-zA-Z0-9-]+\s+){1,3}"
        r"(?:Residency|Apartments|Apartment|Central|Complex|Towers|Heights|Court|Plaza|Station|Junction|"
        r"Hospital|Mall|Park|Road|Rd|Street|St|Avenue|Ave|Enclave|Layout|Vihar|Nagar|Extension))\b"
    ),
)

_TOKEN_VARIANT_PATTERN = re.compile(r"_*\s*LOC\s*_*\s*ENT\s*_*\s*(\d+)\s*_*(?![A-Za-z0-9_])", re.IGNORECASE)


class EntityPreserver:
    """Protects structural delivery identifiers, numeric instructions, and landmarks across translation."""

    def mask(self, text: str, explicit_entities: list[str] | None = None) -> ProtectedText:
        candidates: set[str] = set()
        for item in explicit_entities or []:
            cleaned = item.strip()
            if cleaned:
                candidates.add(cleaned)

        for pattern in _ENTITY_PATTERNS:
            for match in pattern.finditer(text):
                value = match.group(0).strip()
                if value:
                    candidates.add(value)

        # Match longest spans first without overlapping already matched regions
        ordered = sorted(candidates, key=lambda val: (-len(val), val))
        occupied = [False] * len(text)
        spans: list[tuple[int, int, str]] = []

        for entity in ordered:
            prefix = r"\b" if entity[0].isalnum() else ""
            suffix = r"\b" if entity[-1].isalnum() else ""
            pattern = re.compile(f"{prefix}{re.escape(entity)}{suffix}", re.IGNORECASE)
            for match in pattern.finditer(text):
                idx, end = match.start(), match.end()
                matched_text = match.group(0)
                if not any(occupied[idx:end]):
                    for pos in range(idx, end):
                        occupied[pos] = True
                    spans.append((idx, end, matched_text))

        spans.sort(key=lambda item: item[0])
        if not spans:
            return ProtectedText(masked_text=text, placeholders=[], protected_entities=[])

        rebuilt: list[str] = []
        placeholders: list[tuple[str, str]] = []
        protected_entities: list[str] = []
        cursor = 0
        for index, (start, end, entity) in enumerate(spans):
            rebuilt.append(text[cursor:start])
            token = f"__LOC_ENT_{index}__"
            rebuilt.append(token)
            placeholders.append((token, entity))
            if entity not in protected_entities:
                protected_entities.append(entity)
            cursor = end
        rebuilt.append(text[cursor:])

        return ProtectedText(
            masked_text="".join(rebuilt),
            placeholders=placeholders,
            protected_entities=protected_entities,
        )

    def restore_and_verify(
        self,
        translated_text: str,
        protected: ProtectedText,
        *,
        strict: bool = True,
    ) -> str:
        if not protected.placeholders:
            return translated_text

        restored = translated_text
        token_by_index = {str(idx): original for idx, (_, original) in enumerate(protected.placeholders)}

        # Restore exact tokens first
        for token, original in protected.placeholders:
            restored = restored.replace(token, original)

        # Normalize any mutated placeholder spacing/casing produced by external LLMs
        restored = _TOKEN_VARIANT_PATTERN.sub(
            lambda m: token_by_index.get(m.group(1), m.group(0)),
            restored,
        )

        # Verify every protected entity appears in the final text
        missing = [entity for _, entity in protected.placeholders if entity not in restored]
        if missing:
            if strict:
                raise LocatorError(
                    status=502,
                    error_code="ENTITY_PRESERVATION_FAILED",
                    message=f"Translation omitted protected entities: {', '.join(missing)}",
                )
            restored = f"{restored.rstrip()} ({', '.join(missing)})".strip()

        return restored
