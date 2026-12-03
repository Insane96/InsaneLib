# 3.1.0.1-beta
* Updated to NeoForge 26.1.2.130, now the minimum version required
* Fixed crash at startup with NeoForge 26.1.2.117 or newer
* When Looting depends on the weapon that killed the mob, it now also increases the amount of items dropped by mobs that died without an attacker (e.g. fire, fall) shortly after being hit. Previously only the chance of rare drops and equipment was affected

# 3.1.0.0-beta
* Ported the changes from 2.4.36.1 to 2.5.6.0 from 1.21.1

## Data Pack / Modpack creators
* Living entities now stay wet for 5 seconds (configurable) after touching water, rain, or being hit by a Splash or Lingering Water Bottle, dripping water in the meantime. Lava dries them. Being wet does nothing on its own, but other mods and data packs can use it
  * Added the `insanelib:wet` entity sub predicate, usable in loot tables, advancements, enchantments, etc.
  * Added the `/insanelib wetness` command to get, set, add and clear the time entities stay wet for
* Looting can now depend on the weapon that killed the mob, instead of what the killer is holding when the mob dies (e.g. shooting an arrow and then swapping to a sword with Looting no longer works). Disabled by default, can be enabled in the config or by other mods
  * Projectiles use the weapon that shot them. If they weren't shot by a weapon (e.g. snowballs), Looting isn't applied
  * Deaths without an attacker (e.g. fire, fall) use the weapon of the last hit, if taken in the last 5 seconds
  * Looting isn't applied to anything else not caused by a weapon (e.g. TNT, potions, Thorns)
* Added the `insanelib:off_ground_mining_speed` player attribute, the multiplier applied to the mining speed when off ground (0.2 by default like vanilla, 1 means no penalty). Moved from Rune Enchanting
* Thrown tridents damage is now calculated from the attack damage modifiers of the item thrown (moved from Insane's Survival Overhaul), instead of a fixed 8. Vanilla tridents still deal 8, but changes to the trident attack damage (data packs, mods) now apply when thrown too
* Endermen can no longer teleport inside full blocks that can be passed through (e.g. cobwebs, powder snow, or leaves with mods that make them pass through), where they could get stuck, or on top of such blocks if they would fall through them. Can be disabled in the config
* Fixed the `Error sending packet clientbound/minecraft:disconnect` error spamming the server log when a status connection (e.g. a server list ping) fails, for example when reset by the other side. The status protocol has no disconnect packet, so the connection is now closed without trying to send it. Can be disabled in the config
* Increased the slot limit of NeoForge's item handlers (e.g. shulker boxes as items) from 99 to the increased stack limit, so mods inserting items through them no longer split stacks over 99 into multiple slots
* Config screen
  * Modules and features are now shown in a single row, with the button to enable / disable them next to the one to edit their options. Previously they were two separate rows, and all the modules' toggles were listed before the modules' sections
  * SERVER configs can now be edited from the config screen in the main menu (previously "only available while a world is loaded"). The global `config/<modid>-server.toml` file is edited, so worlds with an override in `saves/<world>/serverconfig/` are not affected
  * The SERVER config screen now shows at the top if the global config file or the world's own one (in `serverconfig`) is being edited
* Fixed the `insanelib:feature_enabled` condition being false for SERVER features during the first data pack load, so their recipes were discarded until `/reload`. Data packs are loaded before the SERVER config, so until it's loaded the condition now reads the feature's and the module's toggles from the file NeoForge will load (the world's `serverconfig` override, `config/` or `defaultconfigs/`), using the default values if the file or the option is missing
* Fixed JsonFeatures in the SERVER config not reading their jsons when the world is loaded (only after `/reload`), as the data packs are loaded before the SERVER config, when the feature is still disabled
* Fixed the "Server config reloaded and synced" message being sent twice when saving from the config screen, and being sent in singleplayer ("synced to 0 players")

## Technical
* The config type (COMMON / SERVER / CLIENT) is now per feature instead of per module, so the same module can have features in different config files
  * New `@ConfigType(ModConfig.Type)` annotation for features. Without it the feature uses the config type of its module as before, so existing mods work without changes
  * A module appears in each config file it has features of, with its own section and "Enable" toggle containing only the features of that file. Each toggle enables / disables only the features in its own file, e.g. the client can't disable COMMON or SERVER features. The module's description, "can be disabled" and "enabled by default" apply to all its files
  * New `ILModConfig(modId, type, modEventBus, classLoader)` constructor, that loads the features of the given type of the modules already registered by the mod
  * New `Module.Builder.create(id, name, defaultConfigType, modEventBus)`: modules no longer need a config builder, so they can be created once before all the ILModConfigs. The overload with the builder is deprecated, as is `Module#setConfigBuilder`
  * Modules without features are no longer added to the config ("Enable" toggle included) and a warning is logged
  * CLIENT features are skipped on dedicated servers per feature, also when the mod doesn't create the CLIENT config there
  * A warning is logged for features with a config type for which the mod didn't create an ILModConfig, and for features not loaded because their module was registered after the ILModConfig of their config type was created
* Fixed mods with multiple configs (e.g. a SERVER and a CLIENT one) logging "No module found with ID ..." warnings for features of the configs created later, even if everything was loaded correctly
  * A `module` in `@LoadFeature` that no config registers (e.g. a typo) is now reported once all the mods are loaded, unless the feature's `requiresMods` are missing
  * A `@LoadFeature` without `module` in a mod with multiple modules is now always reported, also when it was loaded in the only module existing at that time
* `Feature.isEnabled(Class)` crashes again (now with a clear message) when the feature failed to load, instead of silently returning false since 3.0.1.0. It still returns false for features not loaded because their `requiresMods` are missing or for CLIENT features on dedicated servers
* Feature names generated from the class name (when `@LoadFeature` has no `name`) now strip the words "Feature", "Server", "Client" and "Common" anywhere in the name (e.g. `ServerHealthFeature` → "Health"). Only whole CamelCase words are removed (e.g. "Featured" or "Servers" are kept), so the name keeps its first letter capitalized and has no double spaces. Previously only "feature" was removed, also inside other words (e.g. `FeaturedItemsFeature` → "d items")
  * Config keys and data paths of features named this way may change
* Fixed configs registered by a mod without ILModConfig making modules read their options. With two SERVER configs, if the other one was synced first the error aborted the event, so the mod's listener for that config never ran and clients kept its default values (e.g. Rune Enchanting's `runes.toml`)
* Item components
  * Added post processors (`ItemComponentsReloadListener.addPostProcessor(type, processor)`), that transform the final value of a component type after both the programmatic providers and the data pack definitions have been applied. They are called for every item having the component (patched or not) and skip items whose component was removed by a data pack
  * Fixed patches of programmatic providers (e.g. ISO's stack sizes) reading SERVER config values not applied when the world is loaded (only after `/reload`): default components are bound before the SERVER config is loaded, so the patches used its default values or the ones of the previous world. They are now computed again once the SERVER config is loaded
  * Patches are now computed again when a SERVER config made with ILModConfig is reloaded while the server is running (e.g. the file edited by hand), and synced to the players if changed
* Added `KillCredit`, that tells who killed an entity and the weapon that did it. Mods can use it to make Looting depend on the weapon that killed the mob (`KillCredit.enable()`), and to declare the weapon of their own entities (`KillCredit.setWeapon`) and damage (`WeaponDamageSource`)
* Added the `Wetness` class (`isWet`, `getTicks`, `setTicks`, `wet`, `dry`)
* Fixed `MCUtils.hurtIgnoreInvulnerability` leaving the entity's last hurt damage set to the damage just dealt, so during the remaining invulnerability frames hits stronger than that damage (instead of stronger than the previous hit) went through

# 3.0.1.0-beta
* Ported 2.4.34.0, 2.4.35.0 and 2.4.36.0 changes from 1.21.1

## Data Pack / Modpack creators
* Mods using `ILModConfig` (InsaneLib included) now automatically get a config screen (NeoForge's `ConfigurationScreen`) in the Mods list (basically all my mods), unless they register their own. Entries without a translation show their config name instead of the raw translation key
* Item Components' "Stack Limit" config option has been replaced by "Increase Stack Limit" (true by default), which raises the vanilla limit of 99 to 1,073,741,823. Requires a Minecraft restart
  * Previously the configured value was ignored by the item, item stack template and component codecs, which always used 9999 since they are built before the config is loaded
  * Item counts over 999 now show as 1k, 1m, 1b
  * The limit is half the max integer value, as vanilla sums the counts of two stacks when merging them (e.g. shift-click), which would overflow and delete the items
* Better Falling Blocks
  * Can now be disabled
  * Fixed falling blocks not going through portals
  * Fixed falling blocks that can't be placed never disappearing when `entity_drops` is false (or the falling block doesn't drop)
  * Fixed falling blocks getting stuck forever on top of insta-break blocks with a collision (e.g. slime blocks) when breaking insta-break blocks is enabled. They now land on them
* Moved "Fix Dupe Exploit" from Better Falling Blocks to Fixes ("Fix Falling Block Dupe"). It now also works when Better Falling Blocks is disabled (vanilla falling blocks going through an End portal)
* Fixed `insanelib:drop_multiplier` loot modifier deleting unstackable items (e.g. tools and armor) matching the item/tag from the loot when `ignore_unstackable` is true (the default). They are now left untouched as intended
* Fixed `insanelib:loot_purger` loot modifier
  * With `start_range` > 0 the start range was subtracted twice, purging all the loot right after `start_range` and reaching 0 only at `start_range + end_range` instead of `end_range`
  * With `apply_to_damageable`, items generated beyond `end_range` were repaired (even fully). Beyond `end_range` the loot is now left untouched
  * Fixed a division by zero when `end_range` is equal to `start_range`
  * Fixed loot generated more than ~46000 blocks from spawn being treated as if it was at spawn
* `insanelib:replace_loot`
  * With `amount_to_replace`, the remaining items no longer lose their components (enchantments, damage, etc.)
  * Empty `chances` or `multipliers` are now reported as an error when loading instead of crashing when generating loot
* Fixed item stacks keeping the components of an `item_components` definition after a `/reload` (or a server change) removed it, until the stack was reloaded from disk
* Fixed possible issues in singleplayer caused by the client and the integrated server modifying `item_components` patches at the same time
* Fixed Player Attributes modifiers being lost after a `/reload`
* Fixed creative tabs being rebuilt from the integrated server thread on `/reload` in singleplayer
* Fixed an invalid `loot_pool_injections` entry breaking the loot table loading. It's now logged and skipped
* Item knockback multiplier (`insanelib:knockback_multiplier`) is no longer applied to knockbacks unrelated to the attack (e.g. an explosion after being hit)
* Time Stop No Player Online
  * Disabling the feature while time is stopped now makes game time and day time advance again without restarting
  * Fixed the functions not being updated after a `/reload`
* The order of features and modules in the config files is now always the same
* An invalid id in a config (e.g. uppercase letters) is now logged and ignored (or the default value is used) instead of crashing

## Technical
* `ILModConfig` can now be used with `ModConfig.Type.SERVER` configs
  * Fixed `Cannot get config value before config is loaded` crash when a SERVER config gets unloaded (server stopping, leaving a singleplayer world). `ModConfigEvent.Unloading` is now ignored and `@Config` fields keep the last values read
  * `ConfigOption#set` (and `Blacklist`, `MinMaxConfig`, `DifficultyBasedConfig`, `ObjTag` options) and `Feature#setEnabledConfig` now do nothing and log a warning if the config is not loaded instead of throwing
  * When the server reloads a SERVER config because its file changed, the config is now synced again to connected clients (NeoForge syncs it only on login) and operators get a chat message
* Added `ConfigUtils#isLoaded` and `ConfigUtils#canSet`
* Added `ILModConfig#getModContainers` and `ILConfigScreen`
* Fixed clients being disconnected when a synced JsonConfig is longer than 32767 characters
* JsonFeature: fixed reloading a JsonConfig removing all the entries read that are equal to the old ones (e.g. records). An empty JsonConfig file is now reported as a parsing error and keeps the old entries
* JsonFeature: `JsonConfig#onLoad` on the client is now called after the config has been synced for configs synced to clients. When joining a server it was called before receiving the server's values
* JsonConfig sync no longer re-reads the json in singleplayer / LAN host, as the lists are shared with the integrated server
* Added `SnapshotList`, a thread-safe list replaced as a whole. JsonConfigs using it as their list are now updated at once on reload, so in singleplayer the client never sees them empty or gets a `ConcurrentModificationException` while the integrated server reloads them. Lists of JsonConfigs read on the client should use it
* `ItemComponentsReloadListener.PATCHED_COMPONENTS` and `SYNCED_PATCHES` are now immutable maps replaced as a whole instead of being modified. Added `ItemComponentsReloadListener#getUnpatchedComponents` (the components bound to the item's holder)
* `ItemComponentsSyncMessage` is now ignored in singleplayer / LAN host, as the patches are shared with the integrated server
* Removed `ItemComponentsFeature.stackLimit`, use `ItemComponentsFeature#getStackLimit`. Added `ItemComponentsFeature#stackSizeCodec`. `Item.ABSOLUTE_MAX_STACK_SIZE` is no longer modified
* Fixed `MCUtils#addAttributeModifierToItemStack` never adding the modifier
* Fixed `DisenchantModifier` and `LootPurgerModifier` created through their `Builder` crashing (blacklist tags left `null`)
* `AttributeModifierOperationSerializer` now serializes the operation as a string (e.g. `"add_value"`), the same format it deserializes, instead of an object
* `ModNBTData#get(ItemStack, ...)` now returns the type default (0/false) like the other variants instead of `null` when the stack has no custom data
* `ModNBTData#remove` no longer creates missing compounds and removes the ones left empty. Removing the last mod data from an item stack now removes the `custom_data` component, so it stacks again with stacks without it
* `Feature.isEnabled(Class)` now returns false instead of crashing for features that are not loaded
* `InsaneLib.ONE_DECIMAL_FORMATTER` is now also available on dedicated servers
* `CurrentAttacker#resolve` now falls back to `getLastHurtByMob()` only if the victim was hurt by it in the current tick
* `ILNearestAttackableTargetGoal`'s default target chance now goes through `reducedTickDelay` like vanilla's (10 -> 5)
* Fixed `SerializableAttributeModifier#fromNetwork` reading the wrong id in the error message for an unknown attribute
* `TimeStopNoPlayerOnline.STOP`, `TC` and `SEASONS` are now the functions' ids
* `ObjTag#isValid` now returns false when the id wasn't found in the registry, as documented. Missing items in `item_components` are now logged and missing ids in `ObjTagValue` lists are skipped

# 3.0.0.0-beta
* Ported to Minecraft 26.1.2 (NeoForge 26.1.2.116, Java 25)

## Data Pack / Modpack creators
* Vanilla renamed many ids and changed many component formats between 1.21.1 and 26.1.2: data packs, `item_components` definitions and json configs must be updated to the new vanilla formats
  * Attribute ids no longer have the `generic.`/`player.` prefix (e.g. `minecraft:generic.movement_speed` is now `minecraft:movement_speed`), including the ones in `players_attribute_modifiers.json`
  * `minecraft:attribute_modifiers` is now a list instead of an object with a `modifiers` field
  * Food effects and eat time are no longer part of `minecraft:food`, they're in `minecraft:consumable`
* Removed `insanelib:enchantability` item component: vanilla now has `minecraft:enchantable` (e.g. `"minecraft:enchantable": {"value": 15}`) which does the same
* Global loot modifiers (`insanelib:replace_loot`, `insanelib:drop_multiplier`, `insanelib:loot_purger`, `insanelib:disenchant`) now support NeoForge's `priority` field (default 1000, higher is applied first)
  * NeoForge now loads every file in `data/<namespace>/loot_modifiers/` and no longer uses `global_loot_modifiers.json`; the order is given by `priority`
* `insanelib:recipe_removal` now checks the result shown by the recipe (recipe book display). Recipes without a display (e.g. special recipes) are never removed
* Fixed loot pool injections (`loot_pool_injections`) not being applied when the world is loaded (they only worked after a `/reload`, using the injections of the previous load)
* Fixed `merge_components` in `item_components` re-adding a component removed by a previous definition for the same item (e.g. one targeting the item and one targeting a tag containing it). A removed component now counts as absent: the merge json alone becomes the new value, and if it's not a valid component the removal is kept and an error is logged
* Fixed a `merge_components` that fails to decode also undoing a previous removal of that component
* Fixed `insanelib:enchant_with_treasure` and `insanelib:enchant_randomly_weightless` loot functions not enchanting books
* Items in the copper `insanelib:equipment/*` tags are now the vanilla copper tools and armor
* Time Stop No Player Online
  * Now stops the day time (world clocks) too, other than the game time
  * The weather integrated pack now uses the `advance_weather` game rule (was `doWeatherCycle`)
* Non-curable effects (`ILMobEffect` / `MCUtils#createEffectInstance`) can no longer be removed by anything that clears all the effects when consumed (milk, totems, `minecraft:clear_all_effects` consume effect); `/effect clear` still removes them

## Technical
* `ResourceLocation` is now `Identifier` in every method signature
* Removed the `MixinExtras` jar-in-jar, NeoForge already provides it
* Loot conditions and functions now implement `codec()` (`ILConditions` and `ILLootFunctions` now register `MapCodec`s)
* Loot modifiers constructors now take the `priority` after the conditions
* `AddEatEffectEvent` is now fired when a food item is consumed (from `Consumable#onConsume`); canceling it prevents the `minecraft:apply_effects` consume effects of the food. Added `getStack()`
* `PlayerUseItemMovSpeedEvent` starting speed modifier is now the one from the item's `minecraft:use_effects` component. `ILEventFactory#onUseItemMovementSpeedModifier` takes the original speed modifier
* `PlayerSprintEvent` is now checked on `LocalPlayer#isSprintingPossible`, so it also stops the player from sprinting, not only from starting to sprint
* Effects cures
  * Removed `MobEffectInstanceAccessor` and `ILMobEffect#fillEffectCures` (NeoForge removed `EffectCure`)
  * Added `ICurableEffectInstance` (implemented on `MobEffectInstance`), `ILMobEffect#canBeCured()`, `MCUtils#isCurable` and `MCUtils#removeCurableEffects`
  * Non-curable effect instances created with `MCUtils#createEffectInstance` are not saved: they become curable again after a reload of the entity
* `MCUtils#computeFoodFormula` now takes the `Consumable` (nullable) to get `eat_seconds`
* `MCUtils#hurtIgnoreInvulnerability` now uses `hurtServer` and always returns false on client side
* `ItemComponentsReloadListener.PROGRAMMATIC_PROVIDERS` now receive a `HolderLookup.Provider` instead of `RegistryAccess`
* Item components patches are now computed on `DefaultDataComponentsBoundEvent` (server side only) instead of `TagsUpdatedEvent`, since default components are now bound after tags
* `RecipeRemovalUtils` is now applied by a `RecipeManager` mixin before recipes are finalized; `RecipeRemovalUtils#removeTaggedRecipes(RecipeMap, HolderLookup.Provider)` replaces the old event handlers
* `ClientUtils`
  * Removed `setRenderColor` and `resetRenderColor` (shader color no longer exists), use the color overload of `blitVerticallyMirrored` instead
  * `blitVerticallyMirrored` now takes a `GuiGraphicsExtractor`
* `ExplosionAccessor` now targets `ServerExplosion`
* `ILBlockTagProvider` and `ILItemTagProvider` no longer take an `ExistingFileHelper`; data generation now uses `GatherDataEvent.Client`
* `ModNBTData#getList` ignores the type parameter, since lists no longer have a fixed type
* `PoolInjectionReloadListener` has been renamed to `PoolInjectionLoader` and is no longer a reload listener: injections are loaded by `ReloadableServerRegistriesMixin` (`PoolInjectionLoader#load(ResourceManager)`) right before loot tables, since loot tables are loaded before reload listeners
* Removed `LootModifierManagerMixin` (NeoForge now sorts loot modifiers by priority)
