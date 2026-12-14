param(
    [switch]$UpdateKong = $true
)

$ErrorActionPreference = "Stop"

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$secretsDir = Join-Path $repoRoot "secrets"
New-Item -ItemType Directory -Path $secretsDir -Force | Out-Null

$javaCmd = if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
    Join-Path $env:JAVA_HOME "bin\java.exe"
} else {
    "java"
}

$tempJava = Join-Path $env:TEMP ("LocatorRsaKeyGen_" + [Guid]::NewGuid().ToString("N") + ".java")
$javaSource = @'
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;

public class LocatorRsaKeyGen {
    public static void main(String[] args) throws Exception {
        Path outDir = Path.of(args[0]);
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair kp = gen.generateKeyPair();

        Base64.Encoder encoder = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII));
        String priv = "-----BEGIN PRIVATE KEY-----\n"
                + encoder.encodeToString(kp.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
        String pub = "-----BEGIN PUBLIC KEY-----\n"
                + encoder.encodeToString(kp.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----\n";

        Files.writeString(outDir.resolve("jwt-private.pem"), priv, StandardCharsets.UTF_8);
        Files.writeString(outDir.resolve("jwt-public.pem"), pub, StandardCharsets.UTF_8);
    }
}
'@

try {
    [System.IO.File]::WriteAllText($tempJava, $javaSource, [System.Text.UTF8Encoding]::new($false))
    & $javaCmd $tempJava $secretsDir
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to generate RSA keypair via Java"
    }
} finally {
    Remove-Item -Path $tempJava -Force -ErrorAction SilentlyContinue
}

$privatePem = [System.IO.File]::ReadAllText((Join-Path $secretsDir "jwt-private.pem")).Trim().Replace("`r`n", "`n")
$publicPem = [System.IO.File]::ReadAllText((Join-Path $secretsDir "jwt-public.pem")).Trim().Replace("`r`n", "`n")

$singleLinePrivate = $privatePem.Replace("`n", "\n")
$singleLinePublic = $publicPem.Replace("`n", "\n")

$envPath = Join-Path $repoRoot ".env"
if (-not (Test-Path $envPath)) {
    Copy-Item (Join-Path $repoRoot ".env.example") $envPath
}

$envContent = [System.IO.File]::ReadAllText($envPath)
$envContent = [regex]::Replace($envContent, "(?m)^JWT_PRIVATE_KEY_PEM=.*$", "JWT_PRIVATE_KEY_PEM=$singleLinePrivate")
$envContent = [regex]::Replace($envContent, "(?m)^JWT_PUBLIC_KEY_PEM=.*$", "JWT_PUBLIC_KEY_PEM=$singleLinePublic")
[System.IO.File]::WriteAllText($envPath, $envContent, [System.Text.UTF8Encoding]::new($false))

Write-Host "[OK] Generated 2048-bit RSA keypair in secrets/ and updated .env" -ForegroundColor Green

if ($UpdateKong) {
    $kongPath = Join-Path $repoRoot "infrastructure\kong\kong.yml"
    $kongText = [System.IO.File]::ReadAllText($kongPath)
    $indentedPub = ($publicPem -split "`n" | ForEach-Object { "          $_" }) -join "`n"

    $consumerBlock = @"
# BEGIN LOCATOR_JWT_CONSUMERS
consumers:
  - username: locator-identity-issuer
    jwt_secrets:
      - key: locator-identity
        algorithm: RS256
        rsa_public_key: |
$indentedPub
# END LOCATOR_JWT_CONSUMERS
"@

    $pluginBlock = @"
        # BEGIN LOCATOR_JWT_ROUTE_PLUGIN
        plugins:
          - name: jwt
            config:
              key_claim_name: iss
              claims_to_verify:
                - exp
        # END LOCATOR_JWT_ROUTE_PLUGIN
"@

    $kongText = [regex]::Replace($kongText, "(?s)# BEGIN LOCATOR_JWT_CONSUMERS.*?# END LOCATOR_JWT_CONSUMERS", $consumerBlock.TrimEnd())
    $kongText = [regex]::Replace($kongText, "(?s)        # BEGIN LOCATOR_JWT_ROUTE_PLUGIN.*?# END LOCATOR_JWT_ROUTE_PLUGIN", $pluginBlock.TrimEnd())
    [System.IO.File]::WriteAllText($kongPath, $kongText.Replace("`r`n", "`n"), [System.Text.UTF8Encoding]::new($false))
    Write-Host "[OK] Updated infrastructure/kong/kong.yml with static RS256 public key" -ForegroundColor Green
}
