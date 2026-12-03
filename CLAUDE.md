# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Minecraft/NeoForge Sources

The decompiled Java sources for Minecraft/NeoForge (26.1.2, `net.neoforged.moddev` plugin) are already extracted to `C:\Users\delvi\.gradle\mc-sources\26.1.2-neoforge\` (also contains the NeoForge and FML loader sources) (normal package layout, e.g. `net/minecraft/world/entity/LivingEntity.java`) — read directly from there with Read/Grep/Glob instead of asking the user.

If missing or needing regeneration, the source jar is in the NeoForm cache at `~/.gradle/caches/neoformruntime/intermediate_results/mergeWithSources_*_output.jar` (pick the most recent by date) — extract it with `unzip` into the folder above, discarding the `.class` files.

## Mixins

Use MixinExtras injectors (`@ModifyExpressionValue`, `@WrapOperation`, `@WrapWithCondition`, `@ModifyReturnValue`, `@Local`, ...) wherever possible instead of plain Mixin ones (`@Redirect`, `@ModifyVariable`, `@Inject` with `cancellable`, `@Overwrite`), as they're compatible with other mods' mixins on the same target.

## Website & Wiki

The website source (if any) is in `D:\Programming\Web Creations\Website\insane96.eu` (git repository, remote `Insane96/Website`). This mod's page is in `projects\mods\<modid>\`, with one folder per Minecraft version.  
The wiki source (if any) is in this repo's parent folder under `<mod_name>.wiki`.

## Changelog

Don't mention config option names in `changelog.md`: describe the change in gameplay terms only (e.g. "now get 2 sockets by default", not "`defaultSockets` config option").
