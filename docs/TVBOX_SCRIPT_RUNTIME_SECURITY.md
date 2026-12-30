# TVBox script runtime security decision

Status: Proposed architecture; implementation is not enabled.

## Context

The current TVBox adapter executes only type=1 MacCMS-style JSON APIs. Import recognizes and preserves JavaScript and Spider/JAR metadata, but those site types remain disabled. Recognition is not execution support.

TVBox scripts are untrusted code supplied by remote source configurations. Compatibility must not be achieved by exposing Android/Java capabilities to scripts.

## Goals

- Add a path to support common TVBox JavaScript APIs without changing domain models or playback engines.
- Keep TVBox-specific protocol handling inside `data/tvbox`.
- Reuse the shared network policy and normalized request/result models.
- Make cancellation, timeouts, resource limits, and unsupported features explicit.
- Preserve the current JSON provider behavior when script support is absent or disabled.

## Non-goals

- Executing arbitrary remote JAR bytecode in the app process.
- Exposing Android APIs, Java reflection, class loading, filesystem access, process execution, or arbitrary sockets to scripts.
- Bypassing DRM, paywalls, authentication controls, or source access restrictions.
- Claiming full TVBox compatibility before testing representative user-provided scripts.

## Proposed component boundary

```
TvBoxProviderFactory
  ├─ MacCmsJsonTvBoxProvider
  └─ TvBoxScriptProvider (future)
       └─ TvBoxScriptRuntimeClient
            └─ isolated Android process / service
                 └─ JS engine (decision pending)
                      └─ narrow request bridge (IPC)
                           └─ host NetworkClient policy
```

The UI, domain layer, and playback coordinator must never receive script objects or TVBox-specific JSON. Script output is converted to the existing `TvBoxCategory`, `TvBoxVod`, `TvBoxVodDetail`, and `TvBoxPlayResult` types.

## Runtime isolation requirements

1. Run script execution outside the main application process. The host must be able to terminate a stuck runtime process; coroutine timeout alone is not a hard CPU limit for arbitrary interpreter code.
2. Do not register Java objects, Android contexts, reflection helpers, class loaders, or generic host-object access in the JavaScript global scope.
3. Expose only a versioned, narrow request bridge. The script asks the host to perform an HTTP request; it does not open sockets itself.
4. Validate every request in the host: HTTP(S) only, no URL user-info, bounded request/response sizes, connect/read/call deadlines, no automatic redirects, and revalidate every redirect target if redirect support is added.
5. Apply SSRF protections before connecting: reject loopback, link-local, private, multicast, unspecified, and other non-public destinations unless an explicit, separately reviewed local-source feature is designed. Re-check resolved addresses and redirect destinations to reduce DNS-rebinding risk.
6. Bound script source size, input/output JSON size, concurrent executions, execution wall time, and IPC message size. Add per-site cancellation and prevent one provider from exhausting the shared worker.
7. Treat all script output as untrusted data. Validate JSON shape, field lengths, URL schemes, headers, and play results before converting to domain models.
8. Do not persist script execution state or credentials in logs. Redact authorization and cookie headers from diagnostics.

## JavaScript engine selection gate

Do not add an engine dependency until a small compatibility/security spike compares at least:

- Android minSdk 23 compatibility and supported ABIs.
- Maintenance activity, licensing, artifact provenance, and dependency size.
- Language compatibility with representative TVBox scripts (ES5/ES6 syntax, JSON, common helper APIs).
- Ability to interrupt/terminate execution reliably from the isolated process.
- Ability to disable host interop, reflection, filesystem, and native access by default.
- Deterministic resource limits and behavior under malformed or adversarial scripts.

Rhino (JVM implementation) and QuickJS (native engine) are candidates for evaluation, not approved choices. Neither should be assumed secure merely because it is an embedded interpreter. Build a fixture suite from legally usable, user-provided examples before selecting one.

## TVBox protocol adapter

Implement protocol support incrementally behind a capability interface:

- initialization and source metadata
- home/category listing
- category pagination
- search and quick search
- detail
- play URL resolution

Each operation needs a typed request/result contract, cancellation propagation, and a per-operation deadline. Unknown methods or unsupported script APIs must return a typed unsupported-capability error rather than silently producing empty content.

## Spider/JAR policy

Spider/JAR remains unsupported by default. Never download a remote JAR and load it with the app's class loader. A future implementation requires a separate threat model, explicit trust/consent policy, signature or integrity strategy, process isolation, narrow IPC, and its own compatibility/security review. Process isolation alone is not a complete sandbox.

## Rollout plan

1. Build protocol and runtime interfaces plus deterministic fake-runtime tests; do not enable imported JS sites.
2. Run an engine-selection spike against a fixture corpus and adversarial tests.
3. Implement the request bridge and isolated worker with hard termination and host-side network policy.
4. Add a disabled-by-default JS provider and opt-in test setting.
5. Validate common scripts, cancellation, network restrictions, memory pressure, and process death before enabling normal use.
6. Keep Spider/JAR disabled until a separate design is approved.

## Acceptance criteria

- No remote script executes in the main app process.
- No Java/Android reflection or filesystem/socket APIs are reachable from the script context.
- Host network policy cannot be bypassed by redirects, URL tricks, or script-provided headers.
- Cancellation and hard timeout terminate the worker and release IPC/network resources.
- Invalid or oversized output cannot crash the app or corrupt stored site configuration.
- Existing type=1 JSON provider tests and behavior remain unchanged.
- Documentation and Settings accurately distinguish recognized, experimental, and supported runtime states.
