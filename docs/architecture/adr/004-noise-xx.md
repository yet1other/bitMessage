# ADR-004: Own Noise XX on cryptography-kotlin

Status: Accepted (fixed decision) · 2026-11-27 · handshake payload extended by [ADR-029](029-identity-in-handshake.md) (signing key and bind signature)

## Context
Fixed: own Noise XX in commonMain on cryptography-kotlin (CryptoKit on iOS, JDK + BouncyCastle on Android),
verified with snow test vectors and interop tests. The mesh loses, duplicates and reorders packets.

Facts checked (cryptography-kotlin 0.6.0 operations matrix, <https://whyoleg.github.io/cryptography-kotlin/primitives/operations/>):
X25519, Ed25519 and ChaCha20-Poly1305 are supported by the JDK provider (Android needs BouncyCastle) and by
CryptoKit; SHA-256, HMAC and HKDF by both. The Apple (CommonCrypto) provider lacks X25519, Ed25519 and
ChaCha20-Poly1305, so iOS must use the CryptoKit provider.

## Options
| Option | Pros | Cons |
|---|---|---|
| A. `Noise_XX_25519_ChaChaPoly_SHA256`, explicit 8-byte nonce + 1024-message replay window, sessions in memory only (chosen) | survives loss and reorder; no nonce reuse after a crash; same suite as bitchat (reference only) | 8 bytes per message; re-handshake after every restart |
| B. Implicit nonces (plain Noise transport) | spec default, smaller | one lost packet breaks the session on a lossy mesh |
| C. Persist sessions across restarts | fewer handshakes | nonce reuse risk after a crash = key compromise |
| D. AESGCM suite | hardware AES | no benefit at these rates; ChaChaPoly is the common choice |

## Decision
A. Prologue = `"bitmessage/noise/1"` + protocol version. Payload of message 2 and 3: PEER_STATE (capabilities
only here). Rekey after 24 h or 2^20 messages. Concurrent initiation: lower `PeerId` stays initiator.
Explicit nonces follow the Noise spec's allowance for application-chosen nonces (as in WireGuard; idea only).

## Consequences
- `:core:crypto` uses the CryptoKit provider on iOS and JDK + BouncyCastle on Android; CI runs vectors on both.
- Every restart costs one handshake per active peer (~3 packets).
