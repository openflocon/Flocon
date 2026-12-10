---
title: Feature Flags Viewer
description: List and search the feature flags evaluated by your app, with their variant and payload, and override them from Flocon.
---

# 🚩 Feature Flags Viewer

Flocon displays the **feature flags** evaluated by your app: for each flag, its provider, its variant and its optional payload. There is no dependency on a feature flag SDK: your app forwards the flags it already evaluated, from Firebase Remote Config, Statsig, LaunchDarkly, an in-house system...

![The provider selector](assets/screenshots/featureflags-list.jpg)

For each flag the desktop shows:

- **Provider**: where the flag comes from (for example `firebase`, `statsig`).
- **Name**: the flag key.
- **State**: `On`, `Off` or `Custom` (an experiment arm, a value...). The variant is colored with it, and each custom variant gets its own color.
- **Variant**: the evaluated variant, a free string (for example `control`, `treatment`, `on`).
- **Payload**: optional, often JSON, displayed formatted in the right panel when you click a flag.
- **Override**: a badge when the flag has a value forced from Flocon (see [Overrides](#overrides)).

## Platform support

| | Android | KMP (iOS / JVM / Wasm) | Swift (iOS / macOS) | Flutter |
|---|:---:|:---:|:---:|:---:|
| Register flags per provider | ✅ | ✅ | ✅ | ✅ |
| Override a flag from the desktop | ✅ | ❌ | ❌ | ❌ |

Overrides need the Kotlin SDK on Android, and your app has to apply them (see [Overrides](#overrides)). On the other platforms the viewer is read only: to try another variant, change it in your provider (or in your own code) and register the flags again.

## Setup

=== "Kotlin"

    === "2.0.1 and later"

        Feature flags are part of the core module (`flocon`, and `flocon-no-op` for release), so there is nothing more to add than the [core dependencies](install-kotlin.md#1-add-the-dependencies).

    === "2.0.0"

        Add the module (the `-no-op` twin keeps the same API in release builds, see [Release builds](install-kotlin.md#release-builds)):

        ```kotlin
        dependencies {
            debugImplementation("io.github.openflocon:flocon-feature-flags:LAST_VERSION")
            releaseImplementation("io.github.openflocon:flocon-feature-flags-no-op:LAST_VERSION")
        }
        ```

    Install the plugin when you start Flocon:

    ```kotlin
    startFlocon(FloconContext(applicationContext)) {
        install(FloconFeatureFlags)
    }
    ```

=== "Swift"

    Feature flags are part of the `Flocon` product. Install the plugin:

    ```swift
    import Flocon

    #if DEBUG
    startFlocon { flocon in
        flocon.install(.featureFlags)
    }
    #endif
    ```

    `Flocon.initialize()` installs every plugin.

=== "Flutter"

    ```bash
    flutter pub add flocon
    ```

    The feature flags plugin is part of the `flocon` package and is always available: no `install(...)` is needed, you only have to start Flocon (see [Flutter SDK](install-flutter.md)). Registering does nothing before Flocon is started, so you can leave the calls in your code.

    ```dart
    import 'package:flocon/flocon.dart';

    await startFlocon((flocon) => flocon..connect(host: 'localhost'));
    ```

## Usage

Register **all the flags of a provider** at once, one provider per feature flag system. Each call **replaces** the flags previously sent for this provider, and they are sent again automatically when the app reconnects to the desktop.

`state` tells the desktop how to color the variant: on, off, or custom for an experiment arm or a value.

=== "Kotlin"

    ```kotlin
    import io.github.openflocon.flocon.Flocon
    import io.github.openflocon.flocon.featureflags.featureFlagsPlugin
    import io.github.openflocon.flocon.featureflags.model.FloconFeatureFlag
    import io.github.openflocon.flocon.featureflags.model.FloconFeatureFlagState

    Flocon.featureFlagsPlugin.register(
        provider = "firebase",
        FloconFeatureFlag(name = "new_checkout", state = FloconFeatureFlagState.Custom, variant = "treatment", payload = """{"buttonColor":"#FF5722"}"""),
        FloconFeatureFlag(name = "dark_mode", state = FloconFeatureFlagState.On, variant = "on"),
        FloconFeatureFlag(name = "onboarding_v2", state = FloconFeatureFlagState.Off, variant = "control"),
    )
    ```

    `register` also takes a `List<FloconFeatureFlag>`.

=== "Swift"

    ```swift
    Flocon.featureFlagsPlugin.sender("firebase").register(
        FloconFeatureFlag(name: "new_checkout", state: .custom, variant: "treatment", payload: #"{"steps": 3}"#),
        FloconFeatureFlag(name: "dark_mode", state: .on, variant: "on"),
        FloconFeatureFlag(name: "onboarding_v2", state: .off, variant: "control")
    )
    ```

    `register` also takes an array. Keep the sender (`let firebase = Flocon.featureFlagsPlugin.sender("firebase")`) to reuse it.

=== "Flutter"

    ```dart
    Flocon.featureFlags.register('firebase', [
      FloconFeatureFlag(name: 'new_checkout', state: FloconFeatureFlagState.custom, variant: 'treatment', payload: '{"steps": 3}'),
      FloconFeatureFlag(name: 'dark_mode', state: FloconFeatureFlagState.on, variant: 'on'),
      FloconFeatureFlag(name: 'onboarding_v2', state: FloconFeatureFlagState.off, variant: 'control'),
    ]);
    ```

### Generic feature flags forwarder

Forward your flags to Flocon each time your provider refreshes them:

=== "Kotlin"

    ```kotlin
    class FeatureFlagsRepository(private val remoteConfig: FirebaseRemoteConfig) {

        fun onFlagsActivated() {
            Flocon.featureFlagsPlugin.register(
                provider = "firebase",
                flags = remoteConfig.all.map { (key, value) ->
                    FloconFeatureFlag(
                        name = key,
                        state = when (value.asString()) {
                            "true" -> FloconFeatureFlagState.On
                            "false" -> FloconFeatureFlagState.Off
                            else -> FloconFeatureFlagState.Custom
                        },
                        variant = value.asString(),
                    )
                },
            )
        }
    }
    ```

=== "Swift"

    ```swift
    func onFlagsRefreshed(_ values: [String: String]) {
        Flocon.featureFlagsPlugin.sender("remote_config").register(
            values.map { key, value in
                FloconFeatureFlag(
                    name: key,
                    state: value == "true" ? .on : value == "false" ? .off : .custom,
                    variant: value
                )
            }
        )
    }
    ```

=== "Flutter"

    ```dart
    void onFlagsRefreshed(Map<String, String> values) {
      Flocon.featureFlags.register('remote_config', [
        for (final entry in values.entries)
          FloconFeatureFlag(
            name: entry.key,
            state: switch (entry.value) {
              'true' => FloconFeatureFlagState.on,
              'false' => FloconFeatureFlagState.off,
              _ => FloconFeatureFlagState.custom,
            },
            variant: entry.value,
          ),
      ]);
    }
    ```

## Overrides

From Flocon Desktop (or an AI agent), you can force the variant and the payload of a flag. The SDK **stores the overrides on the device**, like the network mocks: the app applies them after a restart, even with Flocon Desktop closed. **Reset** goes back to the value served by your provider.

Flocon doesn't evaluate your flags: your app reads the overrides from the SDK and applies them before evaluating its flags. Then it registers its flags as usual, with the effective value, and the value served before the override (`served`).

=== "Kotlin"

    Enable the overrides for your provider when you install the plugin:

    ```kotlin
    startFlocon(FloconContext(applicationContext)) {
        install(FloconFeatureFlags) {
            enableOverrides("amplitude")
        }
    }
    ```

    Observe the overrides of the provider, keyed by flag name, and apply them on top of the served values:

    ```kotlin
    import io.github.openflocon.flocon.featureflags.featureFlagsPlugin
    import io.github.openflocon.flocon.featureflags.model.FloconFeatureFlagOverride

    val overrides: Flow<Map<String, FloconFeatureFlagOverride>> = Flocon.featureFlagsPlugin.overrides("amplitude")

    combine(servedFlags, overrides) { served, overrides ->
        served.map { flag ->
            val override = overrides[flag.name] ?: return@map flag
            flag.copy(variant = override.variant, payload = override.payload)
        }
    }
    ```

    When you register the flags of this provider, send the effective value and the served one:

    ```kotlin
    FloconFeatureFlag(
        name = "shutter-sound-android",
        state = FloconFeatureFlagState.Custom,
        variant = effective.variant,
        payload = effective.payload,
        served = FloconFeatureFlagValue(state = FloconFeatureFlagState.Custom, variant = served.variant, payload = served.payload),
    )
    ```

    In release builds (`flocon-no-op`), `overrides` emits an empty map.

=== "Swift"

    Not available yet: the flags are read only.

=== "Flutter"

    Not available yet: the flags are read only.

An override replaces **both** the variant and the payload. The payload is sent as a raw string and never rewritten: your app's parser decides what it means. The desktop keeps the overrides per device and app, and shows them even when the app doesn't publish the flag anymore, so you can reset them.

## In Flocon Desktop

Open **Feature flags** in the sidebar.

- A **provider selector** at the top switches between the providers your app registered.
- The **filter** field searches the flags by name, variant or payload content.
- The variants present in the list are shown at the top as **colored toggles with their number of flags**: click one to show or hide that variant quickly (`on`, `off`, `control`, `treatment`...).
- Click a flag to see its state, variant and **payload** (formatted when it is JSON) in the right panel, where the payload can be copied.
- In the right panel, the **Served value** is the value of your provider before the override (when the SDK sends it). The **Override** editor starts from the effective value: change the variant or the raw payload, then **Apply**. **Reset** removes the override.

![A flag selected with its payload shown formatted in the right panel](assets/screenshots/featureflags-detail.jpg)

## With AI agents (MCP)

- `list_feature_flags`: the flags registered by the app, with their provider, state and variant. Filter by provider or text.
- `get_feature_flag`: one flag with its state, variant and full payload, its `served` value and its `override`.
- `set_feature_flag_override`: forces the variant and the raw payload of a flag.
- `clear_feature_flag_override`: removes the override (succeeds when there is none).

> "Which feature flags are in a custom variant right now, and what is the payload of `new_checkout`?"

> "Set the volume of `shutter-sound-android` to 0.3 and keep the rest of its payload."

See the [MCP cookbook](mcp-cookbook.md) for full workflows.

## Limitations

- Overrides need the Kotlin SDK on Android and an app that applies them. See [Platform support](#platform-support).
- An override stays on the device until you reset it or clear the app data.
