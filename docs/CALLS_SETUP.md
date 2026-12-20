# Connect voice and video call networking

Connect uses WebRTC for media and Supabase Realtime/Postgres for authenticated call signaling.

## ICE server configuration

The app currently includes Google and Cloudflare STUN endpoints. STUN helps peers discover public network addresses, but it does not relay media. Some mobile carriers, Wi-Fi routers, and symmetric NAT networks require a TURN relay.

For reliable calls across different networks, configure a TURN provider that supports authenticated TURN over UDP and TCP/TLS. Prefer short-lived credentials minted by the provider; do not commit credentials to this repository.

The Android build reads these values from local.properties or the GitHub Actions environment:

- `TURN_SERVER_URLS`: semicolon-separated TURN URLs, for example `turn:turn.example.net:3478;turns:turn.example.net:5349`
- `TURN_SERVER_USERNAME`: TURN username supplied by the provider
- `TURN_SERVER_CREDENTIAL`: TURN credential supplied by the provider

For GitHub Actions builds, add the three values as repository Actions secrets with the exact names above. For local builds, place the values in the developer's untracked `local.properties` file. Never put credentials in Kotlin, Gradle source, SQL migrations, or committed configuration.

If these values are absent, calls continue with STUN-only connectivity. That is useful for testing on simple networks but cannot guarantee connectivity across carrier-grade NAT or restrictive firewalls.

## Verification checklist

1. Install the same signed build on two separate Android devices.
2. Grant microphone permission on both devices; grant camera permission for video.
3. Register push notifications on both devices and allow notifications.
4. Test audio and video once on the same Wi-Fi network.
5. Repeat with one device on Wi-Fi and the other on mobile data.
6. Confirm the callee receives the incoming-call notification while Connect is backgrounded.
7. Confirm the call session becomes `accepted`, an `answer` signal is stored, ICE reaches `CONNECTED`, and audio/video is bidirectional.
8. Test reject, caller cancel, callee hangup, notification expiry, and reconnect after a temporary network loss.

A successful Android build alone does not prove that NAT traversal or real-device media works; steps 4–8 require two physical devices.
