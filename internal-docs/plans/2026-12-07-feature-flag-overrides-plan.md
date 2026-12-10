# Plan d’implémentation des overrides de Feature Flags

> Pour une exécution par agent, utiliser superpowers:executing-plans ou superpowers:subagent-driven-development. Les cases suivent les étapes de l’implémentation.

**Objectif.** Appliquer et réinitialiser un override depuis l’onglet Feature Flags ou le MCP, puis retrouver la valeur effective dans une app Android debug après une relance sans Desktop.

**Architecture.** Desktop est la source de vérité : il stocke les overrides dans Room par `deviceId + packageName` et pousse la liste **complète** à l’app à chaque connexion et après chaque modification, comme les mocks réseau (`setup_mocks`). Le SDK Kotlin remplace tout son état stocké par cette liste, la persiste sur l’appareil et l’expose à l’app. L’app combine les overrides avec les valeurs servies avant le parsing, puis publie ses flags avec la valeur effective et la valeur servie.

**Technologies.** Kotlin Multiplatform, kotlinx.serialization, Flow, Android AtomicFile, Room, Compose Desktop, MCP Kotlin et Koin.

**Spécification.** Décisions validées le 7 décembre 2026. L’édition se fait dans Feature Flags, avec un payload dont le format est déduit du code de l’app. La persistance sur l’appareil appartient au SDK Flocon, comme pour les mocks réseau. Une app Android debug est la première intégration.

## Contraintes communes

- MVP Android du SDK Kotlin. La consultation actuelle reste disponible sur les autres plateformes et avec les anciens SDK, qui ignorent `setup_overrides`.
- Un override remplace le couple variante et payload. Variante obligatoire. Payload envoyé comme chaîne brute facultative, `null` signifie « aucun payload ». Pour ne changer qu’un champ, Desktop préremplit l’autre depuis la valeur effective. La même règle vaut pour un agent qui lit d’abord le flag.
- Le stockage SDK est local à l’installation et survit au changement de processus, à la récupération du provider et à la fermeture de Desktop. L’override reste jusqu’à sa suppression depuis Desktop ou à l’effacement des données de l’app.
- L’app possède la sémantique du flag. Flocon transporte le payload sans le réécrire.
- Il n’y a pas d’accusé de réception : la preuve qu’un override est appliqué est le `register` suivant de l’app (valeur effective + `served`), et le test du consommateur dans l’app.

## Contrat commun

Dans l’enveloppe existante du plugin `feature_flags`, une seule méthode est ajoutée dans les deux `Protocol.kt`.

| Direction | Méthode | Corps |
|---|---|---|
| Desktop → SDK | `setup_overrides` | `{"overrides":[{"provider","name","variant","payload?"}]}` : la liste complète de l’app |
| App → Desktop, via SDK | `register` | Forme actuelle (valeur effective dans les champs historiques), avec `served?` par flag |

- Desktop envoie `setup_overrides` à chaque connexion de l’app (même une liste vide) et après chaque set / clear. Une liste vide supprime tous les overrides stockés.
- `served` contient `state`, `variant`, `payload?` : la valeur servie avant override. Un ancien SDK ne l’envoie jamais.
- Garder `register` compatible. Le décodeur injecté par `data/remote/DI.kt` utilise `ignoreUnknownKeys = true`, un test décode le nouveau `register` avec cette configuration.

## Points de revue

| Cas | Résultat attendu | Tâche |
|---|---|---|
| Deux modifications rapides | Desktop sérialise écriture Room + envoi : l’app reçoit les listes dans l’ordre des écritures | 2 |
| App déconnectée pendant un set / clear | Le message est perdu, l’app reçoit la liste complète à sa prochaine connexion | 2 |
| Un fetch retire du catalogue un flag encore surchargé | La ligne reste visible et réinitialisable dans Desktop, puis disparaît après suppression | 2 et 4 |
| Le JSON est valide mais sa forme ne correspond pas au parser | Le SDK conserve la valeur brute et le parser de l’app garde son comportement de repli | 1 et 4 |
| Le premier appel synchrone survient après une relance sans connexion | Il voit la valeur restaurée | 1 et 4 |

---

## 1. FloconKotlin · stockage et protocole

**Fichiers.** Dans `flocon/flocon/src/`, `Protocol.kt` (`ToDevice.FeatureFlags.Method.SetupOverrides`), `featureflags/FloconFeatureFlagsPlugin.kt`, `featureflags/model/FloconFeatureFlagOverride.kt`, le stockage commonMain et son implémentation Android. Tests dans `jvmTest`.

**Interfaces.**

- `FloconFeatureFlagOverride(variant: String, payload: String?)`.
- `FloconFeatureFlagsConfig.enableOverrides(provider: String)`, appelé dans `install(FloconFeatureFlags) { ... }`.
- `Flocon.featureFlagsPlugin.overrides(provider: String): Flow<Map<String, FloconFeatureFlagOverride>>`, vide si le provider n’a pas activé les overrides et en release (`flocon-no-op`).
- `FloconFeatureFlag.served: FloconFeatureFlagValue? = null`, avec `FloconFeatureFlagValue(state, variant, payload)`.

- [ ] **Tests du plugin.** `setup_overrides` remplace tout l’état stocké ; une liste vide l’efface ; l’état survit à la reconstruction du plugin avec le même stockage ; deux providers avec la même clé restent séparés ; payload nul ou vide ; un provider non activé ne voit rien.
- [ ] **Stockage Android.** Fichier unique écrit avec `AtomicFile` sur le dispatcher d’E/S ; fichier absent ou illisible → état vide journalisé ; une écriture échouée garde le dernier fichier valide.
- [ ] **Lecture au démarrage.** Charger le fichier à l’installation si un provider a activé les overrides, pour que la première lecture après relance voie l’état restauré.
- [ ] **Vérifier.** `./gradlew :flocon:flocon:jvmTest` et `:flocon:flocon:assemble`.

## 2. Flocon Desktop · client et onglet Feature Flags

**Fichiers.** `domain` (`Protocol.kt`, `FeatureFlagDomainModel` avec `served`, `override`, `isPublished`, `FeatureFlagOverrideDomainModel`, `FeatureFlagsRepository`, use cases set / clear), `data/local` (`FeatureFlagOverrideEntity` PK `deviceId, packageName, provider, name`, DAO, datasource, colonnes `served_*` sur `FeatureFlagEntity`, version de `AppDatabase` et schéma), `data/remote` (`setupOverrides`, décodage de `served`), `data/core` (`FeatureFlagsRepositoryImpl`), `composeApp` (`features/featureflags`), scénario `featureflag-overrides` du mode mock.

- [ ] **Repository.** `onDeviceConnected` envoie la liste complète. `setOverride` / `clearOverride` écrivent Room puis renvoient la liste complète, sous un Mutex. Les flags observés, cherchés ou lus portent leur override ; un override dont la clé n’est plus publiée produit une ligne `isPublished = false`. `clearOverride` répété réussit.
- [ ] **Remote.** `setup_overrides` avec `payload` toujours présent (`null` si aucun). Test de décodage du nouveau `register` avec la configuration historique.
- [ ] **Détail.** Afficher valeur servie, override et valeur effective. Éditeur prérempli depuis la valeur effective (variante + payload brut), boutons Apply et Reset. Badge « Override » dans la liste.
- [ ] **Mode mock.** `MockDeviceResponder` répond à `setup_overrides` en republiant les flags avec l’override et `served`.
- [ ] **Vérifier.** `./gradlew :data:core:allTests :data:remote:allTests :composeApp:allTests`.

## 3. Flocon Desktop · MCP et documentation

**Fichiers.** `mcp/src/desktopMain/kotlin/io/github/openflocon/mcp/featureflags/` et son test.

- [ ] **Outils.** `set_feature_flag_override(deviceId?, packageName?, provider, name, variant, payload?)` et `clear_feature_flag_override(deviceId?, packageName?, provider, name)` via `McpTargetResolver` et le même repository que Compose ; écritures idempotentes. `get_feature_flag` et `list_feature_flags` exposent `override`, `served` et `published`.
- [ ] **Tests.** Payloads objet, tableau, texte et nul ; flag inconnu ; variante vide ; clear idempotent.
- [ ] **Documenter.** `internal-docs/protocol/feature-flags.md`, `docs/featureflags.md`, `docs/mcp.md`, `docs/mcp-tools.md`, `plugins/flocon/skills/flocon-mcp/SKILL.md` : parcours agent (lire le flag, retrouver le parser de l’app et ses tests pour déduire variante et payload, conserver les champs non demandés, appliquer, relire).
- [ ] **Vérifier.** `./gradlew :mcp:allTests` et `mkdocs build --strict`.

## 4. App Android debug · appliquer les overrides avant le parsing

**Principe.** L’intégration debug de l’app installe `FloconFeatureFlags` avec `enableOverrides("<provider>")`, combine `Flocon.featureFlagsPlugin.overrides(provider)` avec les expériences servies avant d’émettre, et publie ses flags avec la valeur effective et `served`. Le module de settings de l’app ne dépend pas du SDK : un adaptateur debug fait le lien.

- [ ] **Tester le pipeline.** Override restauré avant l’initialisation, cache absent, fetch puis clear, clear sans valeur servie, payload tableau, payload valide mais refusé par le parser.
- [ ] **Brancher l’adaptateur debug.** Câbler l’état restauré avant l’initialisation du SDK du provider, relayer les changements ensuite.
- [ ] **Conserver l’état servi.** Garder la persistance du provider et les écritures dérivées du fetch à partir de la valeur servie ; exclure les expériences surchargées des expositions envoyées au provider.
- [ ] **Vérifier.** Tests unitaires du module settings, build debug, et build release sans dépendance Flocon dans le module settings.

## 5. Recette intégrée · relance sans Desktop

**Cible.** Émulateur Android sélectionné explicitement, même APK et même compte de test pour tout le scénario. Utiliser une clé déjà publiée (ex. `shutter-sound-android` avec `{"volume":0.6}`).

- [ ] **Relever la référence.** Lire le flag dans Feature Flags et garder la variante et le payload servis.
- [ ] **Appliquer depuis l’onglet.** Saisir `{"volume":0.3}`, Apply, attendre le `register` suivant : valeur effective `0.3`, `served` `0.6`.
- [ ] **Relancer sans Desktop.** Quitter Desktop, `adb -s <serial> shell am force-stop <package>`, relancer l’app, vérifier que le PID a changé et que le premier résultat du parser indique le volume surchargé.
- [ ] **Contrôle MCP.** Rouvrir Desktop. `get_feature_flag` retrouve l’override, `set_feature_flag_override` change le volume, `clear_feature_flag_override` le supprime, l’app revient à la valeur servie.
- [ ] **La suppression survit à la relance.** Fermer Desktop, relancer : le parser lit la valeur servie.
- [ ] **Consigner la preuve.** Versions de l’APK et du SDK, les PID, les réponses MCP et les résultats du parser.

## Ordre de livraison

1. SDK et contrat figé.
2. Desktop et MCP, validés avec le scénario mock `featureflag-overrides` et avec un ancien SDK en lecture seule.
3. App Android debug, avec la recette sur l’émulateur.
