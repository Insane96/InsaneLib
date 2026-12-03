package insane96mcp.insanelib.client;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import insane96mcp.insanelib.core.feature.Module;
import insane96mcp.insanelib.setup.ILModConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * NeoForge's {@link ConfigurationScreen} automatically registered for every mod that creates an {@link ILModConfig}.
 * Mods that register their own {@link IConfigScreenFactory} (in the constructor or in {@code FMLClientSetupEvent}) keep theirs.
 * <p>
 * InsaneLib configs have no translation keys, so when an entry has no translation its config name is shown instead
 * of the raw key. Translations can still be added with the {@code <modid>.configuration.<entry name>} keys.
 * <p>
 * The "Enable" toggle of each module and feature is shown in the same row as the button opening its section.
 */
public class ILConfigScreen {
    private static final String SECTION = "neoforge.configuration.uitext.section";
    private static final String SECTION_TEXT = "neoforge.configuration.uitext.sectiontext";
    private static final Component ON = CommonComponents.OPTION_ON.copy().withStyle(ChatFormatting.GREEN);
    private static final Component OFF = CommonComponents.OPTION_OFF.copy().withStyle(ChatFormatting.RED);

    public static void registerForILMods(final FMLLoadCompleteEvent event) {
        event.enqueueWork(() -> {
            for (ModContainer container : ILModConfig.getModContainers()) {
                if (container.getCustomExtension(IConfigScreenFactory.class).isPresent())
                    continue;
                container.registerExtensionPoint(IConfigScreenFactory.class, ILConfigScreen::create);
            }
        });
    }

    public static Screen create(ModContainer container, Screen parent) {
        if (serverConfigsLoadedFor == null && canLoadServerConfigs(container)) {
            ConfigTracker.INSTANCE.loadConfigs(ModConfig.Type.SERVER, FMLPaths.CONFIGDIR.get());
            serverConfigsLoadedFor = parent;
        }
        return new ConfigurationScreen(container, parent, SectionScreen::new);
    }

    /**
     * The screen to return to that unloads the SERVER configs loaded from the main menu
     */
    @Nullable
    private static Screen serverConfigsLoadedFor;

    /**
     * SERVER configs are only loaded while a world is loaded, so NeoForge doesn't allow editing them from the main menu.
     * When the config screen is opened with no world loaded, the SERVER configs are loaded from the global config folder
     * (the one used by worlds without a {@code serverconfig} override).
     */
    private static boolean canLoadServerConfigs(ModContainer container) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null || minecraft.hasSingleplayerServer() || minecraft.getConnection() != null)
            return false;
        Set<ModConfig> serverConfigs = ModConfigs.getConfigSet(ModConfig.Type.SERVER);
        return serverConfigs.stream().anyMatch(modConfig -> modConfig.getModId().equals(container.getModId()))
                && serverConfigs.stream().allMatch(modConfig -> modConfig.getLoadedConfig() == null);
    }

    /**
     * Unloads the SERVER configs loaded from the main menu once the config screen is closed (ConfigurationScreen is final,
     * so the screen it returns to is checked instead)
     */
    public static void onScreenOpening(final ScreenEvent.Opening event) {
        if (serverConfigsLoadedFor == null || event.getNewScreen() != serverConfigsLoadedFor)
            return;
        serverConfigsLoadedFor = null;
        ConfigTracker.INSTANCE.unloadConfigs(ModConfig.Type.SERVER);
    }

    public static class SectionScreen extends ConfigurationScreen.ConfigurationSectionScreen {
        /**
         * Only set for the top section of a SERVER config, where the file being edited is shown
         */
        @Nullable
        private final ModConfig serverConfig;
        /**
         * The name of the module or feature enabled by each "Enable" toggle in this section, by the toggle's key
         */
        private final Map<String, String> enableToggles = new HashMap<>();

        public SectionScreen(Screen parent, ModConfig.Type type, ModConfig modConfig, Component title) {
            super(parent, type, modConfig, title);
            this.serverConfig = type == ModConfig.Type.SERVER ? modConfig : null;
            this.findEnableToggles();
        }

        public SectionScreen(Context parentContext, Screen parent, Map<String, Object> valueSpecs, String key, Set<? extends UnmodifiableConfig.Entry> entrySet, Component title) {
            super(parentContext, parent, valueSpecs, key, entrySet, title);
            this.serverConfig = null;
            this.findEnableToggles();
        }

        private void findEnableToggles() {
            for (UnmodifiableConfig.Entry entry : context.entries()) {
                if (!(entry.getRawValue() instanceof ModConfigSpec.ConfigValue<?> configValue))
                    continue;
                String name = Module.getEnableToggleName(configValue);
                if (name != null)
                    this.enableToggles.put(entry.getKey(), name);
            }
        }

        @Override
        protected ConfigurationScreen.ConfigurationSectionScreen rebuild() {
            super.rebuild();
            if (this.list != null && this.serverConfig != null)
                this.addEditedFileRow(this.serverConfig);
            return this;
        }

        /**
         * Adds at the top a row showing if the global SERVER config file or the world's one is being edited
         */
        private void addEditedFileRow(ModConfig modConfig) {
            Path path = modConfig.getFullPath();
            // Not loaded from a file (e.g. synced from a server)
            if (path == null)
                return;
            boolean global = path.toAbsolutePath().normalize().equals(FMLPaths.CONFIGDIR.get().resolve(modConfig.getFileName()).toAbsolutePath().normalize());
            Component value;
            Component description;
            if (global) {
                value = Component.literal("Global").withStyle(ChatFormatting.GREEN);
                description = Component.literal("Used by all the worlds without their own copy of this file in their \"serverconfig\" folder");
            }
            else {
                MinecraftServer server = minecraft.getSingleplayerServer();
                value = Component.literal(server != null ? "World (%s)".formatted(server.getWorldData().getLevelName()) : "World").withStyle(ChatFormatting.YELLOW);
                description = Component.literal("This world has its own copy of this file in its \"serverconfig\" folder, so the global file is not used");
            }
            Tooltip tooltip = Tooltip.create(Component.empty()
                    .append(description)
                    .append("\n\n")
                    .append(Component.literal("File: \"%s\"".formatted(FMLPaths.GAMEDIR.get().toAbsolutePath().relativize(path.toAbsolutePath()))).withStyle(ChatFormatting.GRAY)));
            StringWidget label = new StringWidget(Button.DEFAULT_WIDTH, Button.DEFAULT_HEIGHT, Component.literal("Editing config file"), font);
            label.setTooltip(tooltip);
            StringWidget valueWidget = new StringWidget(Button.DEFAULT_WIDTH, Button.DEFAULT_HEIGHT, value, font);
            valueWidget.setTooltip(tooltip);
            this.list.addSmall(label, valueWidget);
            moveLastToFirst(this.list);
        }

        private static <E extends ContainerObjectSelectionList.Entry<E>> void moveLastToFirst(ContainerObjectSelectionList<E> list) {
            List<E> entries = new ArrayList<>(list.children());
            entries.addFirst(entries.removeLast());
            list.replaceEntries(entries);
        }

        @Override
        protected MutableComponent getTranslationComponent(final String key) {
            // "Enable" is redundant next to the ON / OFF button, so toggles are shown with the name of the module or feature
            String toggleName = this.enableToggles.get(key);
            if (toggleName != null && !I18n.exists(getTranslationKey(key)))
                return getTranslationComponent(toggleName);
            return Component.translatableWithFallback(getTranslationKey(key), key);
        }

        /**
         * Same as super but with ON / OFF colored, and adds next to the "Enable" toggles the button opening the section
         * of the module or feature
         */
        @Override
        @Nullable
        protected Element createBooleanValue(final String key, final ModConfigSpec.ValueSpec spec, final Supplier<Boolean> source, final Consumer<Boolean> target) {
            Consumer<Boolean> setter = value -> {
                target.accept(value);
                onChanged(key);
            };
            Element toggle = new Element(getTranslationComponent(key), getTooltipComponent(key, null),
                    new OptionInstance<>(getTranslationKey(key), getTooltip(key, null), (caption, value) -> value ? ON : OFF, Custom.BOOLEAN_VALUES_NO_PREFIX, source.get(),
                            newValue -> undoManager.add(setter, newValue, setter, source.get())));
            String sectionKey = this.enableToggles.get(key);
            if (sectionKey == null)
                return toggle;
            for (UnmodifiableConfig.Entry entry : context.entries()) {
                if (entry.getKey().equals(sectionKey)
                        && entry.getRawValue() instanceof UnmodifiableConfig subsection
                        && context.valueSpecs().get(sectionKey) instanceof UnmodifiableConfig subconfig
                        && !subconfig.isEmpty())
                    return new Element(toggle.name(), toggle.tooltip(),
                            new ToggleAndSectionWidget(toggle.name(), toggle.getWidget(options), createSectionButton(sectionKey, subconfig, subsection)));
            }
            return toggle;
        }

        /**
         * Same as super but creates sub-sections as {@link SectionScreen} so the fallback names apply to them too.
         * Sections with an "Enable" toggle are skipped as they're opened from the toggle's row
         */
        @Override
        @Nullable
        protected Element createSection(final String key, final UnmodifiableConfig subconfig, final UnmodifiableConfig subsection) {
            if (subconfig.isEmpty() || this.enableToggles.containsValue(key))
                return null;
            return new Element(Component.translatable(SECTION, getTranslationComponent(key)), getTooltipComponent(key, null), createSectionButton(key, subconfig, subsection), false);
        }

        private Button createSectionButton(final String key, final UnmodifiableConfig subconfig, final UnmodifiableConfig subsection) {
            String buttonKey = getTranslationKey(key) + ".button";
            return Button.builder(Component.translatable(SECTION, Component.translatable(I18n.exists(buttonKey) ? buttonKey : SECTION_TEXT)),
                            button -> minecraft.setScreen(sectionCache.computeIfAbsent(key,
                                    k -> new SectionScreen(context, this, subconfig.valueMap(), key, subsection.entrySet(), getTranslationComponent(key)).rebuild())))
                    .tooltip(Tooltip.create(getTooltipComponent(key, null)))
                    .width(Button.DEFAULT_WIDTH)
                    .build();
        }
    }

    /**
     * The "Enable" toggle of a module or feature and the button opening its section, side by side in the space of a
     * single widget, as the rows of the options list have only two columns
     */
    private static class ToggleAndSectionWidget extends AbstractContainerWidget {
        private static final int SPACING = 4;

        private final AbstractWidget toggle;
        private final AbstractWidget sectionButton;

        private ToggleAndSectionWidget(Component name, AbstractWidget toggle, AbstractWidget sectionButton) {
            super(0, 0, Button.DEFAULT_WIDTH, Button.DEFAULT_HEIGHT, name, AbstractScrollArea.defaultSettings(0));
            this.toggle = toggle;
            this.sectionButton = sectionButton;
            int width = (this.getWidth() - SPACING) / 2;
            this.toggle.setWidth(width);
            this.sectionButton.setWidth(width);
            this.setPosition(0, 0);
        }

        @Override
        public void setX(int x) {
            super.setX(x);
            this.toggle.setX(x);
            this.sectionButton.setX(x + this.getWidth() - this.sectionButton.getWidth());
        }

        @Override
        public void setY(int y) {
            super.setY(y);
            this.toggle.setY(y);
            this.sectionButton.setY(y);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(this.toggle, this.sectionButton);
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            this.toggle.extractRenderState(graphics, mouseX, mouseY, partialTick);
            this.sectionButton.extractRenderState(graphics, mouseX, mouseY, partialTick);
        }

        /**
         * Never scrollable
         */
        @Override
        protected int contentHeight() {
            return this.getHeight();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
            AbstractWidget narrated = this.sectionButton.isHoveredOrFocused() ? this.sectionButton : this.toggle;
            narrated.updateNarration(narrationElementOutput);
        }
    }
}
