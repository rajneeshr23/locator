from datetime import datetime, timedelta, timezone
import json
from pathlib import Path
from uuid import UUID, uuid4

from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric import rsa
import cv2
from jsonschema import Draft202012Validator
import jwt
import numpy as np
import pytest
from referencing import Registry, Resource

REPO_ROOT = Path(__file__).resolve().parents[3]
EVENT_SCHEMAS_DIR = REPO_ROOT / "shared" / "event-schemas"


def build_schema_validator(schema_filename: str) -> Draft202012Validator:
    common_schema = json.loads((EVENT_SCHEMAS_DIR / "common" / "event-envelope.v1.schema.json").read_text(encoding="utf-8"))
    target_schema = json.loads((EVENT_SCHEMAS_DIR / schema_filename).read_text(encoding="utf-8"))
    registry = Registry().with_resources(
        [
            ("https://locator.dev/schemas/common/event-envelope.v1.schema.json", Resource.from_contents(common_schema)),
            ("./common/event-envelope.v1.schema.json", Resource.from_contents(common_schema)),
        ]
    )
    return Draft202012Validator(target_schema, registry=registry)


def make_signboard_png(*, blue_tint: bool = True, width: int = 320, height: int = 200) -> bytes:
    img = np.zeros((height, width, 3), dtype=np.uint8)
    img[:, :] = (180, 95, 30) if blue_tint else (35, 140, 45)
    cv2.rectangle(img, (40, 45), (275, 115), (245, 245, 245), thickness=-1)
    cv2.rectangle(img, (40, 45), (275, 115), (20, 20, 20), thickness=3)
    cv2.putText(img, "GATE 2 TOWER B", (52, 92), cv2.FONT_HERSHEY_SIMPLEX, 0.75, (15, 15, 15), 2)
    cv2.rectangle(img, (15, 130), (305, 185), (90, 90, 95), thickness=2)
    ok, encoded = cv2.imencode(".png", img)
    assert ok
    return encoded.tobytes()


def make_dark_blank_png() -> bytes:
    img = np.full((120, 160, 3), 15, dtype=np.uint8)
    ok, encoded = cv2.imencode(".png", img)
    assert ok
    return encoded.tobytes()


@pytest.fixture(scope="session")
def rsa_keypair() -> tuple[bytes, str]:
    private_key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    private_pem = private_key.private_bytes(
        encoding=serialization.Encoding.PEM,
        format=serialization.PrivateFormat.PKCS8,
        encryption_algorithm=serialization.NoEncryption(),
    )
    public_pem = private_key.public_key().public_bytes(
        encoding=serialization.Encoding.PEM,
        format=serialization.PublicFormat.SubjectPublicKeyInfo,
    ).decode("ascii")
    return private_pem, public_pem


def mint_access_token(
    private_pem: bytes,
    *,
    user_id: UUID | None = None,
    role: str = "CUSTOMER",
    token_type: str = "access",
) -> str:
    now = datetime.now(timezone.utc)
    return jwt.encode(
        {
            "iss": "locator-identity",
            "sub": str(user_id or uuid4()),
            "email": "customer@locator.test",
            "role": role,
            "token_type": token_type,
            "iat": int(now.timestamp()),
            "exp": int((now + timedelta(minutes=5)).timestamp()),
        },
        private_pem,
        algorithm="RS256",
    )
