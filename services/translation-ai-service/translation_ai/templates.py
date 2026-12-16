import re

from translation_ai.models import DeliveryTemplateItem

_PLACEHOLDER_PATTERN = re.compile(r"\{([a-zA-Z0-9_]+)\}")

_TEMPLATE_CATALOG: dict[str, dict[str, object]] = {
    "arrived_at_landmark": {
        "category": "ARRIVAL",
        "translations": {
            "en": "I have arrived at {landmark}.",
            "hi": "मैं {landmark} पर पहुँच गया हूँ।",
            "ta": "நான் {landmark} அருகே வந்துவிட்டேன்.",
            "te": "నేను {landmark} వద్దకు చేరుకున్నాను.",
            "kn": "ನಾನು {landmark} ಹತ್ತಿರ ತಲುಪಿದ್ದೇನೆ.",
            "mr": "मी {landmark} येथे पोहोचलो आहे.",
        },
    },
    "meet_at_entrance": {
        "category": "ENTRANCE",
        "translations": {
            "en": "Please meet at {entrance_name}.",
            "hi": "कृपया {entrance_name} पर मिलें।",
            "ta": "தயவுசெய்து {entrance_name} அருகே சந்திக்கவும்.",
            "te": "దయచేసి {entrance_name} వద్ద కలవండి.",
            "kn": "ದಯವಿಟ್ಟು {entrance_name} ಬಳಿ ಭೇಟಿಯಾಗಿ.",
            "mr": "कृपया {entrance_name} येथे भेटा.",
        },
    },
    "security_cabin_handover": {
        "category": "HANDOVER",
        "translations": {
            "en": "Security cabin handover at {gate_number}.",
            "hi": "{gate_number} के सिक्योरिटी केबिन पर हैंडओवर करें।",
            "ta": "{gate_number} பாதுகாப்பு அறையில் பார்சலை ஒப்படைக்கவும்.",
            "te": "{gate_number} సెక్యూరిటీ క్యాబిన్ వద్ద హ్యాండోవర్ చేయండి.",
            "kn": "{gate_number} ಭದ್ರತಾ ಕ್ಯಾಬಿನ್ ಬಳಿ ಹ್ಯಾಂಡ್‌ಓವರ್ ಮಾಡಿ.",
            "mr": "{gate_number} येथील सिक्युरिटी केबिनवर सुपूर्द करा.",
        },
    },
    "gate_closed_alternate": {
        "category": "ACCESS_ALERT",
        "translations": {
            "en": "{entrance_name} is locked. Proceeding to {landmark}.",
            "hi": "{entrance_name} बंद है। {landmark} की ओर जा रहा हूँ।",
            "ta": "{entrance_name} பூட்டப்பட்டுள்ளது. {landmark} நோக்கி வருகிறேன்.",
            "te": "{entrance_name} మూసివేయబడింది. {landmark} వైపు వెళ్తున్నాను.",
            "kn": "{entrance_name} ಮುಚ್ಚಲಾಗಿದೆ. {landmark} ಕಡೆಗೆ ಬರುತ್ತಿದ್ದೇನೆ.",
            "mr": "{entrance_name} बंद आहे. {landmark} कडे येत आहे.",
        },
    },
    "waiting_for_flat": {
        "category": "HANDOVER",
        "translations": {
            "en": "Waiting at {entrance_name} for {flat_number} delivery.",
            "hi": "{flat_number} की डिलीवरी के लिए {entrance_name} पर इंतज़ार कर रहा हूँ।",
            "ta": "{flat_number} டெலிவரிக்காக {entrance_name} இல் காத்திருக்கிறேன்.",
            "te": "{flat_number} డెలివరీ కోసం {entrance_name} వద్ద వేచి ఉన్నాను.",
            "kn": "{flat_number} ಡೆಲಿವರಿಗಾಗಿ {entrance_name} ಬಳಿ ಕಾಯುತ್ತಿದ್ದೇನೆ.",
            "mr": "{flat_number} च्या डिलिव्हरीसाठी {entrance_name} येथे थांबलो आहे.",
        },
    },
}


def list_localized_templates(
    language: str,
    supported_languages: tuple[str, ...],
    context_vars: dict[str, str] | None = None,
) -> list[DeliveryTemplateItem]:
    items: list[DeliveryTemplateItem] = []
    vars_map = context_vars or {}
    for key, spec in _TEMPLATE_CATALOG.items():
        translations: dict[str, str] = spec["translations"]  # type: ignore[assignment]
        template_text = translations.get(language) or translations["en"]
        placeholders = _PLACEHOLDER_PATTERN.findall(template_text)
        rendered: str | None = None
        if vars_map:
            rendered = template_text
            for ph in placeholders:
                if ph in vars_map and vars_map[ph].strip():
                    rendered = rendered.replace(f"{{{ph}}}", vars_map[ph].strip())
        items.append(
            DeliveryTemplateItem(
                key=key,
                category=str(spec["category"]),
                language=language if language in translations else "en",
                template=template_text,
                renderedText=rendered,
                placeholders=placeholders,
                supportedLanguages=[lang for lang in supported_languages if lang in translations],
            )
        )
    return items
