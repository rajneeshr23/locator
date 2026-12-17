from dataclasses import dataclass
from functools import lru_cache
from uuid import UUID

from fastapi import Depends, Request
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
import jwt
from jwt import InvalidTokenError, PyJWKClient

from locator_common import LocatorError
from translation_ai.config import TranslationSettings, get_settings

_bearer_scheme = HTTPBearer(auto_error=False)


@dataclass(frozen=True)
class AuthenticatedUser:
    user_id: UUID
    email: str | None
    role: str


@lru_cache(maxsize=4)
def _jwk_client(jwks_uri: str) -> PyJWKClient:
    return PyJWKClient(jwks_uri, cache_keys=True)


def verify_access_token(token: str, settings: TranslationSettings) -> AuthenticatedUser:
    try:
        if settings.jwt_public_key_pem and settings.jwt_public_key_pem.strip():
            signing_key = settings.jwt_public_key_pem.strip().replace("\\n", "\n")
        elif settings.jwt_jwks_uri and settings.jwt_jwks_uri.strip():
            signing_key = _jwk_client(settings.jwt_jwks_uri).get_signing_key_from_jwt(token).key
        else:
            raise LocatorError(
                status=401,
                error_code="UNAUTHORIZED",
                message="JWT verification key is not configured",
            )

        payload = jwt.decode(
            token,
            signing_key,
            algorithms=["RS256"],
            issuer=settings.jwt_issuer or "locator-identity",
            options={"require": ["sub", "iss", "exp"]},
        )
    except LocatorError:
        raise
    except InvalidTokenError as exc:
        raise LocatorError(status=401, error_code="UNAUTHORIZED", message="Invalid or expired access token") from exc
    except Exception as exc:
        raise LocatorError(status=401, error_code="UNAUTHORIZED", message="Failed to verify access token") from exc

    if payload.get("token_type") != "access":
        raise LocatorError(status=401, error_code="UNAUTHORIZED", message="token_type must be access")

    try:
        user_id = UUID(str(payload["sub"]))
    except ValueError as exc:
        raise LocatorError(status=401, error_code="UNAUTHORIZED", message="Invalid token subject") from exc

    return AuthenticatedUser(
        user_id=user_id,
        email=payload.get("email"),
        role=str(payload.get("role") or "CUSTOMER").upper(),
    )


def get_current_user(
    request: Request,
    credentials: HTTPAuthorizationCredentials | None = Depends(_bearer_scheme),
) -> AuthenticatedUser:
    if credentials is None or credentials.scheme.lower() != "bearer" or not credentials.credentials:
        raise LocatorError(status=401, error_code="UNAUTHORIZED", message="Authentication is required")
    settings: TranslationSettings = request.app.state.settings
    return verify_access_token(credentials.credentials, settings)
