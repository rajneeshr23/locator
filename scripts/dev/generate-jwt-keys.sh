#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
SECRETS_DIR="${REPO_ROOT}/secrets"
mkdir -p "${SECRETS_DIR}"

openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "${SECRETS_DIR}/jwt-private.pem" 2>/dev/null
openssl rsa -pubout -in "${SECRETS_DIR}/jwt-private.pem" -out "${SECRETS_DIR}/jwt-public.pem" 2>/dev/null
chmod 600 "${SECRETS_DIR}/jwt-private.pem"

PRIVATE_ONELINE="$(awk '{printf "%s\\n", $0}' "${SECRETS_DIR}/jwt-private.pem" | sed 's/\\n$//')"
PUBLIC_ONELINE="$(awk '{printf "%s\\n", $0}' "${SECRETS_DIR}/jwt-public.pem" | sed 's/\\n$//')"

ENV_FILE="${REPO_ROOT}/.env"
if [ ! -f "${ENV_FILE}" ]; then
  cp "${REPO_ROOT}/.env.example" "${ENV_FILE}"
fi

python3 - "${ENV_FILE}" "${PRIVATE_ONELINE}" "${PUBLIC_ONELINE}" "${REPO_ROOT}/infrastructure/kong/kong.yml" "${SECRETS_DIR}/jwt-public.pem" <<'PY'
import re
import sys
from pathlib import Path

env_path, priv, pub, kong_path, pub_pem_path = sys.argv[1:6]
env_text = Path(env_path).read_text(encoding="utf-8")
env_text = re.sub(r"^JWT_PRIVATE_KEY_PEM=.*$", f"JWT_PRIVATE_KEY_PEM={priv}", env_text, flags=re.M)
env_text = re.sub(r"^JWT_PUBLIC_KEY_PEM=.*$", f"JWT_PUBLIC_KEY_PEM={pub}", env_text, flags=re.M)
Path(env_path).write_text(env_text, encoding="utf-8")

pub_pem = Path(pub_pem_path).read_text(encoding="utf-8").strip()
indented = "\n".join(f"          {line}" for line in pub_pem.splitlines())

consumer_block = f"""# BEGIN LOCATOR_JWT_CONSUMERS
consumers:
  - username: locator-identity-issuer
    jwt_secrets:
      - key: locator-identity
        algorithm: RS256
        rsa_public_key: |
{indented}
# END LOCATOR_JWT_CONSUMERS"""

plugin_block = """        # BEGIN LOCATOR_JWT_ROUTE_PLUGIN
        plugins:
          - name: jwt
            config:
              key_claim_name: iss
              claims_to_verify:
                - exp
        # END LOCATOR_JWT_ROUTE_PLUGIN"""

kong_text = Path(kong_path).read_text(encoding="utf-8")
kong_text = re.sub(r"# BEGIN LOCATOR_JWT_CONSUMERS.*?# END LOCATOR_JWT_CONSUMERS", consumer_block, kong_text, flags=re.S)
kong_text = re.sub(r"        # BEGIN LOCATOR_JWT_ROUTE_PLUGIN.*?# END LOCATOR_JWT_ROUTE_PLUGIN", plugin_block, kong_text, flags=re.S)
Path(kong_path).write_text(kong_text, encoding="utf-8")
PY

echo "[OK] Generated 2048-bit RSA keypair in secrets/, updated .env and infrastructure/kong/kong.yml"
