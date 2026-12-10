# Feature Flags

`plugin`: `feature_flags`

| Direction        | `method`          | Body               |
|------------------|-------------------|--------------------|
| Mobile → Desktop | `register`        | `FeatureFlags`     |
| Desktop → Mobile | `setup_overrides` | `FeatureFlagOverrides` |

`register` is sent on registration and on each (re)connection, one message per provider. `setup_overrides` is sent by the desktop on each connection of the app and after each change of an override.

## `register` (Mobile → Desktop)

The body **replaces** all the flags previously sent for this `provider`. Flags sent by a previous app session (`appInstance`) are dropped.

### `FeatureFlags`

| Key        | Type                | Description                                        |
|------------|---------------------|----------------------------------------------------|
| `provider` | `String`            | Provider of the flags (ex: `firebase`, `statsig`)  |
| `flags`    | `List<FeatureFlag>` | All the flags of this provider                     |

### `FeatureFlag`

`state`, `variant` and `payload` are the **effective** value: the one the app evaluates, with the override applied.

| Key       | Type          | Description                                                  |
|-----------|---------------|--------------------------------------------------------------|
| `name`    | `String`      | Flag key                                                     |
| `state`   | `String`      | `on`, `off`, or `custom` (an experiment arm, a value...). An unknown value is read as `custom` |
| `variant` | `String`      | Evaluated variant (ex: `control`, `treatment`, `on`)         |
| `payload` | `String?`     | Optional payload attached to the variant, often a JSON string |
| `served`  | `FeatureFlagValue?` | Optional. The value served by the provider **before** the override. Only sent by the SDKs that support overrides; older SDKs never send it |

### `FeatureFlagValue`

| Key       | Type      | Description                            |
|-----------|-----------|----------------------------------------|
| `state`   | `String`  | `on`, `off` or `custom`                |
| `variant` | `String`  | Served variant                         |
| `payload` | `String?` | Served payload                         |

### Example

```json
{
  "provider": "amplitude",
  "flags": [
    {
      "name": "shutter-sound-android", "state": "custom", "variant": "treatment", "payload": "{\"volume\":0.3}",
      "served": { "state": "custom", "variant": "treatment", "payload": "{\"volume\":0.6}" }
    },
    { "name": "dark_mode", "state": "on", "variant": "on" }
  ]
}
```

## `setup_overrides` (Desktop → Mobile)

The **complete** list of the overrides of this device and app (all the providers). The SDK replaces its whole stored state with it, like the network `setup_mocks`: an override missing from the list is removed, and an empty list removes them all.

The desktop is the source of truth: it stores the overrides per `deviceId` + `packageName` (whatever the app instance) and sends the list on each connection of the app and after each change. The SDK persists the list on the device, so the app applies the overrides after a restart with Flocon Desktop closed. The SDK only applies the overrides of the providers that enabled them; it registers the flags again afterwards, with the effective values and `served`.

### `FeatureFlagOverrides`

| Key         | Type                        | Description                     |
|-------------|-----------------------------|---------------------------------|
| `overrides` | `List<FeatureFlagOverride>` | Every override of the app       |

### `FeatureFlagOverride`

An override replaces both the variant and the payload of the flag.

| Key        | Type      | Description                                                           |
|------------|-----------|-----------------------------------------------------------------------|
| `provider` | `String`  | Provider of the flag                                                  |
| `name`     | `String`  | Flag key                                                              |
| `variant`  | `String`  | Variant the app receives                                              |
| `payload`  | `String?` | Raw payload the app receives, never rewritten by Flocon. Always sent, `null` = no payload |

### Example

```json
{
  "overrides": [
    { "provider": "amplitude", "name": "shutter-sound-android", "variant": "treatment", "payload": "{\"volume\":0.3}" },
    { "provider": "amplitude", "name": "dark_mode", "variant": "off", "payload": null }
  ]
}
```

## Compatibility

- An SDK that doesn't know `setup_overrides` ignores it: the flags stay read only.
- A desktop that doesn't know `served` ignores it (`ignoreUnknownKeys`).
