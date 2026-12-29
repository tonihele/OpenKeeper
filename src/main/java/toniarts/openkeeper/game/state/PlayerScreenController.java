/*
 * Copyright (C) 2014-2016 OpenKeeper
 *
 * OpenKeeper is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * OpenKeeper is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with OpenKeeper.  If not, see <http://www.gnu.org/licenses/>.
 */
package toniarts.openkeeper.game.state;

import com.jme3.math.Vector3f;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.WatchedEntity;
import com.simsilica.es.filter.FieldFilter;
import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.NiftyEventSubscriber;
import de.lessvoid.nifty.NiftyIdCreator;
import de.lessvoid.nifty.builder.ControlBuilder;
import de.lessvoid.nifty.builder.ControlDefinitionBuilder;
import de.lessvoid.nifty.builder.EffectBuilder;
import de.lessvoid.nifty.builder.ImageBuilder;
import de.lessvoid.nifty.controls.Console;
import de.lessvoid.nifty.controls.Label;
import de.lessvoid.nifty.controls.ListBox;
import de.lessvoid.nifty.controls.ListBoxSelectionChangedEvent;
import de.lessvoid.nifty.controls.Tab;
import de.lessvoid.nifty.controls.TabSelectedEvent;
import de.lessvoid.nifty.controls.TextField;
import de.lessvoid.nifty.controls.label.builder.LabelBuilder;
import de.lessvoid.nifty.controls.textfield.builder.TextFieldBuilder;
import de.lessvoid.nifty.effects.EffectEventId;
import de.lessvoid.nifty.elements.Element;
import de.lessvoid.nifty.elements.render.ImageRenderer;
import de.lessvoid.nifty.elements.render.PanelRenderer;
import de.lessvoid.nifty.render.image.CompoundImageMode;
import de.lessvoid.nifty.render.image.areaprovider.FullImageAreaProvider;
import de.lessvoid.nifty.screen.Screen;
import de.lessvoid.nifty.spi.sound.SoundHandle;
import de.lessvoid.nifty.tools.Color;
import de.lessvoid.nifty.tools.SizeValue;
import de.lessvoid.nifty.tools.SizeValueType;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.Battle;
import toniarts.openkeeper.game.component.CallToArms;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.KeeperSpellCast;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.PayDayClock;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.KeeperSpellCost;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.player.PlayerResearchControl;
import toniarts.openkeeper.game.data.ResearchableEntity;
import toniarts.openkeeper.game.state.session.SaveGame;
import toniarts.openkeeper.game.state.session.SaveGameFolder;
import toniarts.openkeeper.game.sound.GlobalCategory;
import toniarts.openkeeper.game.sound.GlobalType;
import toniarts.openkeeper.game.sound.MentorType;
import toniarts.openkeeper.gui.nifty.AbstractCreatureCardControl.CreatureUIState;
import toniarts.openkeeper.gui.nifty.CreatureCardControl;
import toniarts.openkeeper.gui.nifty.CreatureCardEventListener;
import toniarts.openkeeper.gui.nifty.CreaturePortraitScrollControl;
import toniarts.openkeeper.gui.nifty.CustomTabControl;
import toniarts.openkeeper.gui.nifty.CustomTabGroupControl;
import toniarts.openkeeper.gui.nifty.FitHeightRepeatStrategy;
import toniarts.openkeeper.gui.nifty.ListBoxScrollbarControl;
import toniarts.openkeeper.gui.nifty.NiftyUtils;
import toniarts.openkeeper.gui.nifty.WorkerAmountControl;
import toniarts.openkeeper.gui.nifty.WorkerEqualControl;
import toniarts.openkeeper.gui.nifty.effect.SimpleHintEx;
import toniarts.openkeeper.gui.nifty.flowlayout.FlowLayoutControl;
import toniarts.openkeeper.gui.nifty.guiicon.GuiIconBuilder;
import toniarts.openkeeper.gui.nifty.icontext.IconTextBuilder;
import toniarts.openkeeper.gui.nifty.jme.ResearchEffectControl;
import toniarts.openkeeper.gui.nifty.table.TableRow;
import toniarts.openkeeper.tools.convert.AssetsConverter;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureSpell;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.tools.convert.map.TriggerAction;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.AssetUtils;
import toniarts.openkeeper.utils.Utils;
import toniarts.openkeeper.view.PlayerInteractionState;
import toniarts.openkeeper.view.PlayerInteractionState.InteractionState.Type;
import toniarts.openkeeper.view.PossessionInteractionState;
import toniarts.openkeeper.view.SystemMessageState;
import toniarts.openkeeper.view.filter.PossessionGamma;
import toniarts.openkeeper.view.filter.PossessionMasks;
import toniarts.openkeeper.view.minimap.MinimapPanelState;
import toniarts.openkeeper.view.text.DoorIconTextParser;
import toniarts.openkeeper.view.text.RoomIconTextParser;
import toniarts.openkeeper.view.text.SpellIconTextParser;
import toniarts.openkeeper.view.text.TrapIconTextParser;

import java.io.File;
import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import javax.annotation.Nullable;

/**
 *
 * @author ArchDemon
 */
public final class PlayerScreenController implements IPlayerScreenController {

    private enum PauseMenuState {

        MAIN, OBJECTIVE, GAME, LOAD, SAVE, GRAPHICS, SOUND, CONTROLS, CAMERAS, CAMERA_EDIT, QUIT, CONFIRMATION;
    }

    private PauseMenuSettings pauseMenuSettings;
    private final SaveGameFolder saveGameFolder = new SaveGameFolder();
    private List<SaveGameFolder.Entry> savedGames = List.of();
    private String overwriteSaveName;
    private String deleteSaveName;
    private boolean askQuickLoad = false;

    private static final String NOT_IMPLEMENTED_TEXT = "Currently not implemented";
    private static final String FLASH_EFFECT_KEY = "flash";
    
    private static final Logger logger = System.getLogger(PlayerScreenController.class.getName());

    public static final float SCREEN_UPDATE_INTERVAL = 0.250f;
    private static final java.awt.Color RESEARCH_COLOR = new java.awt.Color(0.569f, 0.106f, 0.31f, 0.6f);
    private static final java.awt.Color RECHARGE_COLOR = new java.awt.Color(1f, 1f, 1f, 0.7f);

    /**
     * The Reaper Talisman's free one shot Reaper. It is never on the spell
     * tab, the original casts it only from the Talisman
     */
    private static final short ONE_SHOT_REAPER_SPELL_ID = 14;

    public float lastUpdate = 0;

    private PlayerState state;
    private Nifty nifty;
    private Screen screen;
    private Creature.GammaEffect possessionGammaEffect = Creature.GammaEffect.NORMAL;
    private PossessionGamma possessionGamma;

    private Element selectedButton;
    private final Set<Element> unaffordableSpells = new HashSet<>();
    private final Set<Element> unaffordableRooms = new HashSet<>();
    private final Map<Element, String> workshopIconTints = new HashMap<>();
    private Label tooltip;
    private boolean initHud = false;
    private String cinematicText;
    private float cinematicTextTime;
    private int cinematicTextScroll;
    private EntityData entityData;
    private EntitySet battles;
    private Element battleButton;
    private final BattleAlarm battleAlarm = new BattleAlarm();
    private int battleIndex = -1;
    private CreatureCardManager creatureCardManager;
    private EntitySet payDayClocks;
    private ResearchEffectControl payDayRing;
    private float payDayTimeLeft;
    private int payDayCost;
    private PayDayClock payDayClock;
    private boolean payDayWarned;
    private boolean payDayCostShown;
    private float payDayBlinkTime;
    private Color goldColor;
    private int gold;
    private EntitySet callToArmsBanners;
    private WatchedEntity possessedCreature;
    private boolean possessedCreatureHealthShown;
    private int possessedCreatureLevelShown;
    private int lastImpCount = -1;
    private EntitySet spellCasts;
    private final Map<Short, Float> spellRechargeLeft = new HashMap<>();
    private PossessionInteractionState.Action possessionAction = PossessionInteractionState.Action.MELEE;

    private final TrapIconTextParser trapIconTextParser = new TrapIconTextParser();
    private final DoorIconTextParser doorIconTextParser = new DoorIconTextParser();
    private final SpellIconTextParser spellIconTextParser = new SpellIconTextParser(this::getSpellManaCost);
    private final RoomIconTextParser roomIconTextParser = new RoomIconTextParser();
    private final HudButtonFlasher buttonFlasher = new HudButtonFlasher(this::setButtonFlashing, this::playFlashSound);
    private final Set<String> flashingButtons = new HashSet<>();

    public PlayerScreenController(PlayerState state, Nifty nifty) {
        this.state = state;
        this.nifty = nifty;
    }

    @Override
    public void update(float tpf) {
        buttonFlasher.update(tpf);
        if (screen != null && SCREEN_HUD_ID.equals(screen.getScreenId())) {
            var tabs = screen.findNiftyControl("tabs-hud", CustomTabGroupControl.class);
            if (tabs != null) {
                tabs.refreshLayout();
            }
        }
        updateCinematicTextScroll(tpf);
        updateSpellRecharge(tpf);
        updatePayDayWarning(tpf);
        lastUpdate += tpf;

        if (lastUpdate >= SCREEN_UPDATE_INTERVAL) {
            if (creatureCardManager != null) {
                creatureCardManager.update(tpf);

                // Create Imp costs more the more imps we have. The price is baked
                // into the icon tooltips, so rebuild the tab, which also updates
                // the affordability
                int impCount = creatureCardManager.getImpCount();
                if (impCount != lastImpCount) {
                    lastImpCount = impCount;
                    populateSpellTab();
                }
            }
            if (payDayClocks != null && payDayClocks.applyChanges()) {
                updatePayDay();
            }
            if (battles != null && battles.applyChanges()) {
                showBattleButton();
            }
            updatePossessedCreature();
            updateCallToArms();
            if (state != null && screen != null && SCREEN_HUD_ID.equals(screen.getScreenId())) {
                updateWorkshopAvailability();
            }
            lastUpdate = 0;
        }
        battleAlarm.update(tpf, battleButton != null && battleButton.isVisible()
                && screen != null && SCREEN_HUD_ID.equals(screen.getScreenId()) && !state.isPaused());
    }

    /**
     * A speech text taller than its panel waits 8 s, then moves up one pixel
     * every 200 ms until its end shows (DKII.EXE 0x40A3E0)
     */
    private void updateCinematicTextScroll(float tpf) {
        if (screen == null || !SCREEN_CINEMATIC_ID.equals(screen.getScreenId())) {
            return;
        }
        Element text = screen.findElementById("speechText");
        if (text == null || text.getParent() == null || text.getHeight() == 0) {
            return; // Not laid out yet
        }
        cinematicTextTime += tpf;
        int overflow = Math.max(0, text.getHeight() - text.getParent().getHeight());
        int scroll = (int) Math.min(Math.max(0, cinematicTextTime - 8f) / 0.2f, overflow);
        if (scroll != cinematicTextScroll) {
            cinematicTextScroll = scroll;
            text.setConstraintY(SizeValue.px(-scroll));
            text.getParent().layoutElements();
        }
    }

    private void updatePayDay() {
        for (Entity entity : payDayClocks) {
            payDayClock = entity.get(PayDayClock.class);
            payDayTimeLeft = payDayClock.getTimeLeftFraction();
            payDayCost = payDayClock.cost;
        }
        if (payDayRing != null) {
            payDayRing.setResearch(payDayTimeLeft);
        }
    }

    /**
     * The gold figure warns about the pay day (DKII.EXE 0x414BC0). While the
     * pay day is near, and for 10 seconds after it, the figure shows minus
     * the cost of the pay day every other half second: red when the gold
     * doesn't cover it, blue when it does.
     */
    private void updatePayDayWarning(float tpf) {
        if (payDayClock == null || state == null) {
            return;
        }
        payDayBlinkTime = (payDayBlinkTime + tpf) % 1f;

        // The level's cut off time, in ticks. DK II takes 100 when the level has none
        float cutOff = state.getKwdFile().getVariables().get(Variable.MiscVariable.MiscType.PAY_DAY_CUT_OFF_TIME_SECONDS).getValue();
        boolean warning = payDayClock.isWarning((cutOff == 0 ? 100 : cutOff) / state.getKwdFile().getGameLevel().getTicksPerSec(),
                payDayWarned);
        payDayWarned |= warning;
        if (payDayCostShown != (warning && payDayBlinkTime >= 0.5f)) {
            payDayCostShown = !payDayCostShown;
            showGold();
        }
    }

    private void showGold() {
        Label label = nifty.getScreen(SCREEN_HUD_ID).findNiftyControl("gold", Label.class);
        if (goldColor == null) {
            goldColor = label.getColor();
        }
        if (payDayCostShown) {
            label.setText(Integer.toString(-payDayCost));
            label.setColor(new Color(gold < payDayCost ? "#FF4B4B" : "#00B2EB"));
        } else {
            label.setText(Integer.toString(gold));
            label.setColor(goldColor);
        }
    }

    /**
     * The ring round the pay day coin shows the time left to the next pay day,
     * it empties counterclockwise towards the pay day (DKII.EXE 0x415000).
     * Like in the original, the ring is behind the coin and shows
     * through its six windows. Drawn over the HUD, so the coin is drawn again
     * over the ring, and it is made again each time the HUD comes back.
     */
    private void initPayDayRing() {
        Element payDay = screen.findElementById("payDay");
        if (payDay == null) {
            return;
        }
        if (payDayRing != null) {
            payDayRing.getElement().markForRemoval();
        }
        payDayRing = new ControlBuilder(ResearchEffectControl.CONTROL_NAME) {
            {
                parameter("image", "Textures/GUI/Windows/payday-Hp.png");
                parameter("frontImage", "Textures/GUI/Windows/payday-BG.png");
            }
        }.build(payDay).getControl(ResearchEffectControl.class);
        payDayRing.initJme(state.app);
        payDayRing.setResearch(payDayTimeLeft);
    }

    /**
     * Watches the possessed creature while the possession screen is up, the
     * client can't look its components up. Released when the possession ends.
     *
     * @return the possessed creature, or {@code null} if nothing is possessed
     */
    private WatchedEntity watchPossessedCreature() {
        EntityId target = screen != null && SCREEN_POSSESSION_ID.equals(screen.getScreenId())
                ? state.stateManager.getState(PossessionInteractionState.class).getTarget() : null;
        if (possessedCreature != null && !possessedCreature.getId().equals(target)) {
            possessedCreature.release();
            possessedCreature = null;
        }
        if (target != null && possessedCreature == null) {
            possessedCreature = entityData.watchEntity(target, Health.class, CreatureExperience.class);
            possessedCreatureHealthShown = false;
        }
        return possessedCreature;
    }

    /**
     * Sizes the possession HUD health bar by the possessed creature's health,
     * and shows the spells of its level. The creature is watched while the
     * possession screen is up, and released when the possession ends. Called
     * from the render thread, like the rest of the screen update.
     */
    private void updatePossessedCreature() {
        WatchedEntity target = watchPossessedCreature();
        if (target == null || !target.applyChanges() && possessedCreatureHealthShown) {
            return;
        }
        possessedCreatureHealthShown = true;

        // The creature may have gained a level, and with it a spell
        CreatureExperience experience = target.get(CreatureExperience.class);
        Creature creature = state.getPossessionCreature();
        if (experience != null && creature != null && experience.level != possessedCreatureLevelShown) {
            initPossessionAttacks(creature);
            updatePossessionSelectedItem(possessionAction);
        }

        Health health = target.get(Health.class);
        Element bar = screen.findElementById("creature-health");
        if (health == null || bar == null || health.maxHealth <= 0) {
            return;
        }
        int percent = Math.clamp(Math.round(100f * health.health / health.maxHealth), 0, 100);
        bar.setConstraintWidth(new SizeValue(percent, SizeValueType.Percent));
        bar.getParent().layoutElements();
    }

    @Override
    public void cleanup() {
        stopPossessionGamma();
        if (spellCasts != null) {
            spellCasts.release();
            spellCasts = null;
        }
        spellRechargeLeft.clear();
        if (creatureCardManager != null) {
            creatureCardManager.cleanup();
            creatureCardManager = null;
        }
        if (payDayClocks != null) {
            payDayClocks.release();
            payDayClocks = null;
        }
        payDayRing = null;
        battleAlarm.stop();
        battleButton = null;
        if (battles != null) {
            battles.release();
            battles = null;
        }
        if (callToArmsBanners != null) {
            callToArmsBanners.release();
            callToArmsBanners = null;
        }
        if (possessedCreature != null) {
            possessedCreature.release();
            possessedCreature = null;
        }

        // The screen controller might sometimes stay in memory
        // So make sure we clean these up or we end up cumulating a lot of uncollectable garbage (memory-leak)
        state = null;
        entityData = null;
        screen = null;
    }

    /**
     * Re-establish the player state reference after it has been cleaned up, e.g. when the game is
     * resumed from the end game screen
     *
     * @param state the player state
     */
    void setState(PlayerState state) {
        this.state = state;
    }

    /**
     * Make a HUD button flash, or stop it from flashing. Can be called from
     * any thread, the flashing is applied on the render thread.
     *
     * @param buttonType the button type
     * @param targetId the room, spell, door, trap or button id
     * @param targetButtonType the misc button type, if the type is a misc button
     * @param enabled flash on or off
     * @param time how many seconds to flash, 0 flashes until stopped
     */
    public void flashButton(TriggerAction.MakeType buttonType, short targetId, TriggerAction.ButtonType targetButtonType, boolean enabled, int time) {
        buttonFlasher.flash(buttonType, targetId, targetButtonType, enabled, time);
    }

    private void playFlashSound() {

        // DK II's flash sound (0x412FC0), not while the game is paused
        if (!state.isPaused()) {
            playSound(GlobalCategory.GUI_BUTTON_ICON, String.valueOf(GlobalType.GUI_BUTTON_FLASH.getId()));
        }
    }

    private void setButtonFlashing(String buttonKey, boolean flashing) {
        Screen hud = nifty.getScreen(SCREEN_HUD_ID);
        Element button = HudButtonFlasher.CREATURE_TAB.equals(buttonKey)
                ? getCreatureTabButton(hud) : hud.findElementById(buttonKey);
        if (button == null) {
            return;
        }
        // The flash is a custom effect of its own, so it neither starts with the button nor stops its other effects
        if (!flashing) {
            if (flashingButtons.remove(buttonKey)) {
                button.resetSingleEffect(EffectEventId.onCustom, FLASH_EFFECT_KEY);
            }
        } else if (flashingButtons.add(buttonKey)) {
            try {
                button.startEffect(EffectEventId.onCustom, null, FLASH_EFFECT_KEY);
            } catch (RuntimeException e) {

                // A button whose flash can't be shown mustn't take the game down
                logger.log(Level.WARNING, "Can't flash button " + buttonKey, e);
            }
        }
    }

    private static Element getCreatureTabButton(Screen hud) {
        CustomTabGroupControl tabs = hud.findNiftyControl("tabs-hud", CustomTabGroupControl.class);
        return tabs != null ? tabs.getTabButton(0) : null;
    }

    @Override
    public void select(String iState, String id) {
        buttonFlasher.stop(iState.trim().toLowerCase() + "_" + id.trim());
        Type type = Type.valueOf(iState.toUpperCase());
        if (type == Type.SELL) {
            this.playButtonSound(GlobalCategory.GUI_SELL);
        } else if (type == Type.ROOM) {
            this.playButtonSound(GlobalCategory.GUI_BUTTON_TAB_ROOMS);
        } else if (type == Type.SPELL) {
            KeeperSpell spell = state.getKwdFile().getKeeperSpellById(Integer.parseInt(id));
            if (spell != null) {
                this.playButtonSound(spell.getSoundCategoryGui());
            }
        } else if (type == Type.TRAP || type == Type.DOOR) {
            this.playButtonSound(GlobalCategory.GUI_BUTTON_TAB_WORKSHOP);
        } else if (type == Type.QUERY) {
            this.playButtonSound(GlobalCategory.GUI_BUTTON_INFO);
        }
        state.interactionState.setInteractionState(type, Integer.parseInt(id));
    }

    public void toggleGui() {
        if (!nifty.getCurrentScreen().getScreenId().equals(SCREEN_EMPTY_ID))
            nifty.gotoScreen(SCREEN_EMPTY_ID);
        else
            nifty.gotoScreen(SCREEN_HUD_ID);
    }

    @Override
    public void togglePanel() {
        buttonFlasher.stop("toggleButton");
        // FIXME work but not properly. Map should not move with other things. Need HUD redesign
        Element element = nifty.getScreen(SCREEN_HUD_ID).findElementById("bottomPanel");

        if (!element.getUserDataKeys().contains("toggle")) {
            element.setUserData("toggle", false);
        }

        boolean toggled = element.getUserData("toggle");
        if (toggled) {
            element.setMarginTop(new SizeValue(0, SizeValueType.Pixel));
            playSound(GlobalCategory.GUI_BUTTON_SIZE, String.valueOf(GlobalType.GUI_BUTTON_SIZE_NORMIN.getId()));
        } else {
            element.setMarginTop(new SizeValue(156, SizeValueType.Pixel));
            playSound(GlobalCategory.GUI_BUTTON_SIZE, String.valueOf(GlobalType.GUI_BUTTON_SIZE_HIDE.getId()));
        }
        element.setUserData("toggle", !toggled);
        element.getParent().layoutElements();
    }

    @Override
    public void toggleObjective() {
        playSound(GlobalCategory.OPTIONS, String.valueOf(GlobalType.OPTIONS_CLICK_10.getId()));
        Element element = nifty.getScreen(SCREEN_HUD_ID).findElementById("objective");
        if (element.isVisible()) {
            element.hide();
        } else {
            showObjective(element);
        }
    }

    private void showObjective(Element element) {
        GameLevel gameLevel = state.stateManager.getState(GameClientState.class).getLevelData().getGameLevel();

        Label mainObjective = element.findNiftyControl("mainObjective", Label.class);
        mainObjective.setText(gameLevel.getMainObjective());

        Label subObjective1 = element.findNiftyControl("subObjective1", Label.class);
        subObjective1.setText(gameLevel.getSubObjective1());
        Label subObjective2 = element.findNiftyControl("subObjective2", Label.class);
        subObjective2.setText(gameLevel.getSubObjective2());
        Label subObjective3 = element.findNiftyControl("subObjective3", Label.class);
        subObjective3.setText(gameLevel.getSubObjective3());

        element.layoutElements();
        // skipcq: JAVA-W1062
        element.show();
    }

    @Override
    public void pauseMenu() {

        // Pause or resume state
        state.setPaused(!state.isPaused());
    }

    @Override
    public void onPaused(boolean paused) {
        // Set the menuButton
        Element menuButton = nifty.getScreen(SCREEN_HUD_ID).findElementById("menuButton");
        if (paused) {
            battleAlarm.stop();
            menuButton.startEffect(EffectEventId.onCustom, null, "select");
        } else {
            menuButton.stopEffect(EffectEventId.onCustom);
            if (pauseMenuSettings != null) {
                pauseMenuSettings.cleanup();
                pauseMenuSettings = null;
            }
        }
        // skipcq: JAVA-W1062
        nifty.getScreen(SCREEN_HUD_ID).findElementById("optionsMenu").setVisible(paused);
        if (paused) {
            this.playButtonSound("GUI_BUTTON_OPTIONS");
            if (askQuickLoad) {
                showQuickLoadConfirmation();
            } else {
                pauseMenuNavigate(PauseMenuState.MAIN.name(), null, null, null);
            }
        } else if (pauseMenuSettings != null) {
            pauseMenuSettings.cleanup();
            pauseMenuSettings = null;
        }
        askQuickLoad = false;
    }

    @Override
    public void pauseMenuNavigate(String menu, String backMenu, String confirmationTitle, String confirmMethod) {
        Element optionsMenu = nifty.getScreen(SCREEN_HUD_ID).findElementById("optionsMenu");
        MenuPage page = new MenuPage(optionsMenu.findNiftyControl("#title", Label.class),
                optionsMenu.findElementById("#columnOne"), optionsMenu.findElementById("#columnTwo"),
                optionsMenu.findElementById("#navigationColumnOne"), optionsMenu.findElementById("#navigationColumnTwo"));
        page.clear();

        if (pauseMenuSettings != null) {
            pauseMenuSettings.cleanup();
            pauseMenuSettings = null;
        }

        // TODO: @ArchDemon: I think we need to do modern (not original) game menu
        switch (PauseMenuState.valueOf(menu)) {
            case MAIN -> buildMainPage(page);
            case OBJECTIVE -> buildObjectivePage(page);
            case GAME -> buildGamePage(page);
            case LOAD -> buildLoadPage(page);
            case SAVE -> buildSavePage(page);
            case GRAPHICS -> buildGraphicsPage(page);
            case SOUND -> buildSoundPage(page);
            case CONTROLS -> buildControlsPage(page);
            case CAMERAS -> buildCamerasPage(page);
            case CAMERA_EDIT -> buildCameraEditPage(page, confirmationTitle);
            case QUIT -> buildQuitPage(page);
            case CONFIRMATION -> buildConfirmationPage(page, backMenu, confirmationTitle, confirmMethod);
        }

        // build menu items
        // FIXME id="#image" and "#text" already exist
        for (GameMenu item : page.items) {
            new IconTextBuilder("menu-" + NiftyIdCreator.generate(), String.format("Textures/GUI/Options/%s.png", item.id), item.title, item.action,
                    GlobalCategory.OPTIONS, "i-back".equals(item.id) ? GlobalType.OPTIONS_CLICK_11.getId() : GlobalType.OPTIONS_CLICK_10.getId()) {
                {
                }
            }.build(item.parent);
        }

        // Fix layout
        NiftyUtils.resetContraints(page.title);
        optionsMenu.layoutElements();
    }

    private void buildMainPage(MenuPage page) {
        page.title.setText("${menu.94}");

        page.items.add(new GameMenu("i-objective", "${menu.537}", navigateAction(PauseMenuState.OBJECTIVE), page.columnOne));
        page.items.add(new GameMenu("i-game", "${menu.97}", navigateAction(PauseMenuState.GAME), page.columnOne));
        if (getSinglePlayerServer() != null) {
            page.items.add(new GameMenu("i-load", "${menu.143}", navigateAction(PauseMenuState.LOAD), page.columnOne));
            page.items.add(new GameMenu("i-save", "${menu.201}", navigateAction(PauseMenuState.SAVE), page.columnOne));
        }
        page.items.add(new GameMenu("i-quit", "${menu.1266}", String.format("pauseMenuNavigate(%s,%s,null,null)",
                PauseMenuState.QUIT.name(), PauseMenuState.MAIN.name()), page.columnTwo));
        page.items.add(new GameMenu("i-restart", "${menu.1269}", "pauseMenu()", page.columnTwo));
        page.items.add(new GameMenu("i-accept", "${menu.142}", "pauseMenu()", page.navigationOne));
    }

    private void buildObjectivePage(MenuPage page) {
        page.title.setText("${menu.537}");

        GameLevel gameLevel = state.stateManager.getState(GameClientState.class).getLevelData().getGameLevel();
        buildTextLabel("${menu.1408}", "textGold", page.columnOne);
        buildTextLabel(gameLevel.getMainObjective(), "text", page.columnOne);
        buildTextLabel("${menu.1409}", "textGold", page.columnOne);
        buildTextLabel(gameLevel.getSubObjective1(), "text", page.columnOne);
        buildTextLabel(gameLevel.getSubObjective2(), "text", page.columnOne);
        buildTextLabel(gameLevel.getSubObjective3(), "text", page.columnOne);
        addContinueAndBack(page, PauseMenuState.MAIN);
    }

    private void buildGamePage(MenuPage page) {
        page.title.setText("${menu.97}");

        page.items.add(new GameMenu("i-graphics", "${menu.96}", navigateAction(PauseMenuState.GRAPHICS), page.columnOne));
        page.items.add(new GameMenu("i-audio", "${menu.95}", navigateAction(PauseMenuState.SOUND), page.columnOne));
        page.items.add(new GameMenu("i-controls", "${menu.98}", navigateAction(PauseMenuState.CONTROLS), page.columnTwo));
        page.items.add(new GameMenu("i-camera", "${menu.1490}", navigateAction(PauseMenuState.CAMERAS), page.columnTwo));
        addContinueAndBack(page, PauseMenuState.MAIN);
    }

    private void buildLoadPage(MenuPage page) {
        page.title.setText("${menu.143}");

        buildSavedGamesList(page.columnOne, true);
        if (!savedGames.isEmpty()) {
            page.items.add(new GameMenu("i-load", "${menu.143}", "loadSavedGame()", page.columnTwo));
            addDeleteSavedGame(page, PauseMenuState.LOAD);
        }
        addContinueAndBack(page, PauseMenuState.MAIN);
    }

    private void buildSavePage(MenuPage page) {
        page.title.setText("${menu.201}");

        buildSavedGamesList(page.columnOne, false);
        buildTextLabel("${menu.1393}", "textNormal", page.columnOne);
        new TextFieldBuilder("saveGameName", "") {
            {
                width("60%");
            }
        }.build(page.columnOne);
        page.items.add(new GameMenu("i-save", "${menu.201}", "saveGame()", page.columnTwo));
        if (!savedGames.isEmpty()) {
            addDeleteSavedGame(page, PauseMenuState.SAVE);
        }

        pauseMenuSettings = new PauseMenuSettings(nifty, state.app, nifty.getScreen(SCREEN_HUD_ID));
        pauseMenuSettings.buildAutoSave(page.columnTwo);
        addContinueAndBack(page, PauseMenuState.MAIN);
    }

    /**
     * Deleting a save isn't in DK II, it's an addition
     */
    private static void addDeleteSavedGame(MenuPage page, PauseMenuState listPage) {
        page.items.add(new GameMenu("I-Delete", "${menu.202}", String.format("deleteSavedGame(%s)", listPage.name()), page.columnTwo));
    }

    private void buildGraphicsPage(MenuPage page) {
        page.title.setText("${menu.96}");

        pauseMenuSettings = new PauseMenuSettings(nifty, state.app, nifty.getScreen(SCREEN_HUD_ID));
        pauseMenuSettings.buildGraphics(page.columnOne, page.columnTwo);
        page.items.add(new GameMenu("i-accept", "${menu.201}", "applyGraphicsSettings()", page.columnTwo));
        addContinueAndBack(page, PauseMenuState.GAME);
    }

    private void buildSoundPage(MenuPage page) {
        page.title.setText("${menu.95}");

        pauseMenuSettings = new PauseMenuSettings(nifty, state.app, nifty.getScreen(SCREEN_HUD_ID));
        pauseMenuSettings.buildSound(page.columnOne);
        page.items.add(new GameMenu("i-accept", "${menu.201}", "applySoundSettings()", page.columnTwo));
        addContinueAndBack(page, PauseMenuState.GAME);
    }

    private void buildControlsPage(MenuPage page) {
        page.title.setText("${menu.98}");

        pauseMenuSettings = new PauseMenuSettings(nifty, state.app, nifty.getScreen(SCREEN_HUD_ID));
        pauseMenuSettings.buildControls(page.columnOne, page.columnTwo);
        addContinueAndBack(page, PauseMenuState.GAME);
    }

    private void buildCamerasPage(MenuPage page) {
        page.title.setText("${menu.1490}");

        for (int cameraNumber = 1; cameraNumber <= 3; cameraNumber++) {
            // The user camera texts are in order: 1486, 1487, 1488
            page.items.add(new GameMenu("i-camera", "${menu." + (1485 + cameraNumber) + "}",
                    String.format("pauseMenuNavigate(%s,%s,${menu.%d},null)", PauseMenuState.CAMERA_EDIT.name(),
                            PauseMenuState.CAMERAS.name(), 1485 + cameraNumber), page.columnOne));
        }
        addContinueAndBack(page, PauseMenuState.GAME);
    }

    private void buildCameraEditPage(MenuPage page, String confirmationTitle) {
        page.title.setText(confirmationTitle);

        buildTextLabel("${menu.1686}", "textNormal", page.columnOne);
        buildTextLabel(NOT_IMPLEMENTED_TEXT, "textNormal", page.columnOne);
        page.items.add(new GameMenu("i-accept", "${menu.1489}", navigateAction(PauseMenuState.CAMERAS), page.columnOne));
        addContinueAndBack(page, PauseMenuState.CAMERAS);
    }

    private void buildQuitPage(MenuPage page) {
        page.title.setText("${menu.1266}");

        if (state.stateManager.getState(EndGameState.class) != null) {
            page.items.add(new GameMenu("i-quit", "${menu.2913}", String.format("pauseMenuNavigate(%s,%s,${menu.2913},quitToDebriefing())",
                    PauseMenuState.CONFIRMATION.name(), PauseMenuState.QUIT.name()), page.columnOne));
        } else {
            page.items.add(new GameMenu("i-quit", "${menu.12}", String.format("pauseMenuNavigate(%s,%s,${menu.12},quitToMainMenu())",
                    PauseMenuState.CONFIRMATION.name(), PauseMenuState.QUIT.name()), page.columnOne));
        }
        page.items.add(new GameMenu(Utils.isWindows() ? "i-exit_to_windows" : "i-quit", Utils.isWindows() ? "${menu.13}" : "${menu.14}",
                String.format("pauseMenuNavigate(%s,%s,%s,quitToOS())", PauseMenuState.CONFIRMATION.name(),
                        PauseMenuState.QUIT.name(), (Utils.isWindows() ? "${menu.13}" : "${menu.14}")), page.columnOne));
        addContinueAndBack(page, PauseMenuState.MAIN);
    }

    private void buildConfirmationPage(MenuPage page, String backMenu, String confirmationTitle, String confirmMethod) {
        page.title.setText(confirmationTitle);
        // Column one
        new LabelBuilder("confirmLabel", "${menu.15}") {
            {
                style("textNormal");
            }
        }.build(page.columnOne);

        page.items.add(new GameMenu("i-accept", "${menu.21}", confirmMethod, page.columnOne));
        page.items.add(new GameMenu("i-accept", "${menu.142}", "pauseMenu()", page.navigationOne));
        page.items.add(new GameMenu("i-back", "${menu.20}", String.format("pauseMenuNavigate(%s,null,null,null)", backMenu),
                page.navigationTwo));
    }

    private static String navigateAction(PauseMenuState menu) {
        return String.format("pauseMenuNavigate(%s,null,null,null)", menu.name());
    }

    /**
     * Adds the continue (resume game) and back buttons shared by all pause sub menus
     */
    private static void addContinueAndBack(MenuPage page, PauseMenuState backMenu) {
        page.items.add(new GameMenu("i-accept", "${menu.142}", "pauseMenu()", page.navigationOne));
        page.items.add(new GameMenu("i-back", "${menu.20}", navigateAction(backMenu), page.navigationTwo));
    }

    private static void buildTextLabel(String text, String labelStyle, Element parent) {
        new LabelBuilder("label-" + NiftyIdCreator.generate(), text) {
            {
                style(labelStyle);
                wrap(true);
                alignLeft();
                textHAlignLeft();
                width("90%");
            }
        }.build(parent);
    }

    /**
     * Lists the saves like DK II does, the newest first with the name and when
     * it was saved
     *
     * @param parent the element to add the list to
     * @param selectNewest whether to select the newest save
     */
    private void buildSavedGamesList(Element parent, boolean selectNewest) {
        savedGames = saveGameFolder.list();
        if (savedGames.isEmpty()) {
            buildTextLabel("${menu.2128}", "textNormal", parent);
            return;
        }

        Element savedGamesList = new ControlBuilder("savedGames", "table") {
            {
                parameter("vertical", "on");
                parameter("displayItems", "8");
                parameter("selection", "Single");
                parameter("forceSelection", Boolean.toString(selectNewest));
                parameter("colCount", "3");
                parameter("col0", "${menu.83};45;java.lang.String;#32050c30");
                parameter("col1", "${menu.2042};20;java.lang.String;#32050c30");
                parameter("col2", "${menu.2730};35;java.lang.String;#00752430");
                width("90%");
            }
        }.build(parent);
        ListBoxScrollbarControl.enableFor(savedGamesList);
        ListBox<TableRow> listBox = nifty.getScreen(SCREEN_HUD_ID).findNiftyControl("savedGames", ListBox.class);
        DateTimeFormatter dateFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault());
        for (int i = 0; i < savedGames.size(); i++) {
            SaveGameFolder.Entry save = savedGames.get(i);
            listBox.addItem(new TableRow(i, save.name(), save.level(), dateFormat.format(save.time())));
        }
    }

    @NiftyEventSubscriber(id = "savedGames")
    public void onSavedGameSelected(final String id, final ListBoxSelectionChangedEvent<TableRow> event) {

        // On the save page, a save to overwrite
        Element saveName = nifty.getScreen(SCREEN_HUD_ID).findElementById("saveGameName");
        if (saveName != null && !event.getSelectionIndices().isEmpty()) {
            saveName.getNiftyControl(TextField.class).setText(savedGames.get(event.getSelectionIndices().get(0)).name());
        }
    }

    @Override
    public void loadSavedGame() {
        List<Integer> selection = nifty.getScreen(SCREEN_HUD_ID).findNiftyControl("savedGames", ListBox.class).getSelectedIndices();
        if (selection.isEmpty() || getSinglePlayerServer() == null) {
            return;
        }

        if (loadGame(saveGameFolder.getFile(savedGames.get(selection.get(0)).name()))) {
            // DK II requests Options 833 after loading the menu selection (0x403E9D).
            playSound(GlobalCategory.OPTIONS, String.valueOf(GlobalType.OPTIONS_NICEWAHBONGDIGI_2.getId()));
        }
    }

    /**
     * Quick load. DK II loads the quick save right away, this asks "Are you
     * sure?" first in the options menu, so a stray key doesn't throw the game
     * away. Without a quick save it says "No saved games available".
     */
    public void quickLoad() {
        if (getSinglePlayerServer() == null) {
            return;
        }
        if (!Files.exists(saveGameFolder.getFile(SaveGameFolder.QUICK_SAVE_NAME))) {
            showSystemMessage("${menu.2128}");
            return;
        }

        // The menu opens once the game has paused
        if (state.isPaused()) {
            showQuickLoadConfirmation();
        } else {
            askQuickLoad = true;
            pauseMenu();
        }
    }

    private void showQuickLoadConfirmation() {
        pauseMenuNavigate(PauseMenuState.CONFIRMATION.name(), PauseMenuState.MAIN.name(), "${menu.1753}", "confirmQuickLoad()");
    }

    @Override
    public void confirmQuickLoad() {
        loadGame(saveGameFolder.getFile(SaveGameFolder.QUICK_SAVE_NAME));
    }

    private boolean loadGame(Path file) {
        try {
            state.loadGame(SaveGame.read(file));
            return true;
        } catch (IOException | RuntimeException ex) {
            logger.log(Level.ERROR, "Failed to load " + file + "!", ex);
            showSystemMessage(ex.getMessage());
            return false;
        }
    }

    /**
     * Quick save, like DK II's: saves over the quick save without asking. The
     * mentor's speech waits its turn and doesn't wait for the save (0x405FAB)
     */
    public void quickSave() {
        SoundState soundState = state.stateManager.getState(SoundState.class);
        if (getSinglePlayerServer() != null && soundState != null) {
            soundState.attachMentorSpeech(MentorType.NONGA006, null);
        }
        writeSaveGame(SaveGameFolder.QUICK_SAVE_NAME, false);
    }

    @Override
    public void deleteSavedGame(String listPage) {
        List<Integer> selection = nifty.getScreen(SCREEN_HUD_ID).findNiftyControl("savedGames", ListBox.class).getSelectedIndices();
        if (selection.isEmpty()) {
            return;
        }

        deleteSaveName = savedGames.get(selection.get(0)).name();
        pauseMenuNavigate(PauseMenuState.CONFIRMATION.name(), listPage, "${menu.202}", String.format("confirmDeleteSavedGame(%s)", listPage));
    }

    @Override
    public void confirmDeleteSavedGame(String listPage) {
        try {
            saveGameFolder.delete(deleteSaveName);
        } catch (IOException ex) {
            logger.log(Level.ERROR, "Failed to delete " + deleteSaveName + "!", ex);
            showSystemMessage(ex.getMessage());
        }
        pauseMenuNavigate(listPage, null, null, null);
    }

    @Override
    public void saveGame() {
        String name = nifty.getScreen(SCREEN_HUD_ID).findNiftyControl("saveGameName", TextField.class).getRealText().strip();
        if (!saveGameFolder.isValidName(name)) {
            return;
        }

        // An existing save is only overwritten after asking
        if (Files.exists(saveGameFolder.getFile(name))) {
            overwriteSaveName = name;
            pauseMenuNavigate(PauseMenuState.CONFIRMATION.name(), PauseMenuState.SAVE.name(), "${menu.201}", "overwriteSaveGame()");
            return;
        }
        writeSaveGame(name, true);
        pauseMenu();
    }

    @Override
    public void overwriteSaveGame() {
        writeSaveGame(overwriteSaveName, true);
        pauseMenu();
    }

    /**
     * Saves the game. Says "Game Saved." when the file is written.
     *
     * @param name the name of the save
     * @param fromSaveMenu saved from the save menu, which DK II (0x42A920)
     * announces by cutting off the line of speech being spoken, the mentor's
     * "Game saved" and a sound. Its quick save has a speech of its own
     */
    private void writeSaveGame(String name, boolean fromSaveMenu) {
        GameServerState gameServerState = getSinglePlayerServer();
        if (gameServerState == null) {
            return;
        }

        Path file = saveGameFolder.getFile(name);
        gameServerState.save(file, state.getClientSave()).whenComplete((result, ex) -> state.app.enqueue(() -> {
            if (ex != null) {
                logger.log(Level.ERROR, "Failed to save " + file + "!", ex);
                showSystemMessage(ex.getMessage());
            } else {
                showSystemMessage("${menu.562}");
                SoundState soundState = state.stateManager.getState(SoundState.class);
                if (fromSaveMenu && soundState != null) {
                    soundState.stopSpeech();
                    soundState.attachMentorSpeech(MentorType.NONGA008, null);
                    playSound(GlobalCategory.OPTIONS, String.valueOf(GlobalType.OPTIONS_NICEWAHBONGDIGI.getId()));
                }
            }
        }));
    }

    private void showSystemMessage(String text) {
        SystemMessageState systemMessageState = state.stateManager.getState(SystemMessageState.class);
        if (systemMessageState != null) {
            systemMessageState.addMessage(SystemMessageState.MessageType.INFO, text);
        }
    }

    /**
     * Gets the game server, the game can only be saved and loaded in a single
     * player game
     *
     * @return the game server, or {@code null} in a multiplayer game
     */
    @Nullable
    private GameServerState getSinglePlayerServer() {
        GameServerState gameServerState = state.stateManager.getState(GameServerState.class);
        return gameServerState != null && !gameServerState.isMultiplayer() ? gameServerState : null;
    }

    @Override
    public void applyGraphicsSettings() {
        if (pauseMenuSettings != null) {
            pauseMenuSettings.applyGraphics();
        }
    }

    @Override
    public void applySoundSettings() {
        if (pauseMenuSettings != null) {
            pauseMenuSettings.applySound();
        }
    }

    @Override
    public void grabGold() {
        state.grabGold(100);
        buttonFlasher.stop("goldButton");
    }

    @Override
    public void zoomToDungeon() {
        state.zoomToDungeon();
    }

    /**
     * "Resize Map" button, left click zoom in one level (or into zoomed mode from fit).
     */
    public void resizeMap() {
        buttonFlasher.stop("zoomButton");
        playButtonSound("GUI_BUTTON_ZOOM");
        MinimapPanelState minimapPanelState = state.stateManager.getState(GameClientState.class).getMinimapPanelState();
        if (minimapPanelState != null) {
            minimapPanelState.zoomIn();
        }
    }

    /**
     * "Resize Map" button, right click: zoom out one level (or back to fit mode).
     */
    public void resizeMapDown() {
        MinimapPanelState minimapPanelState = state.stateManager.getState(GameClientState.class).getMinimapPanelState();
        if (minimapPanelState != null) {
            minimapPanelState.zoomOut();
        }
        buttonFlasher.stop("zoomButton");
    }

    @Override
    public String getTooltipText(String bundleId) {
        String result = Utils.getMainTextResourceBundle().getString(bundleId);

        return state.getTooltipText(result);
    }

    /**
     * What the next pay day costs, for the gold's tooltip
     *
     * @return the cost
     */
    public int getPayDayCost() {
        return payDayCost;
    }

    /**
     * Battle tab right click: zoom to the next battle of our creatures. Each
     * click moves on to the next battle.
     */
    public void zoomToBattle() {
        List<Entity> playerBattles = getPlayerBattles();
        if (!playerBattles.isEmpty()) {
            battleIndex = (battleIndex + 1) % playerBattles.size();
            zoomToPosition(playerBattles.get(battleIndex).get(Battle.class).position);
        }
    }

    private List<Entity> getPlayerBattles() {
        short playerId = state.getPlayer().getId();
        List<Entity> playerBattles = new ArrayList<>();
        for (Entity battle : battles) {
            if (battle.get(Battle.class).playerIds.contains(playerId)) {
                playerBattles.add(battle);
            }
        }
        playerBattles.sort(Comparator.comparing(Entity::getId));
        return playerBattles;
    }

    /**
     * The Battle tab, the flashing crossed blades, shows while our creatures
     * fight. DK II flies an icon to the tab with two sounds when the first of
     * our creatures joins a battle, we just play the sounds.
     */
    private void showBattleButton() {
        boolean visible = !getPlayerBattles().isEmpty();
        if (battleButton != null && battleButton.isVisible() != visible) {
            battleButton.setVisible(visible);
            if (visible) {
                playSound(GlobalCategory.GUI_BUTTON_TAB_NEW_COMBAT, String.valueOf(GlobalType.GUI_BUTTON_TABSLAB.getId()));
                playSound(GlobalCategory.GUI_BUTTON_TAB_NEW_COMBAT, String.valueOf(GlobalType.GUI_BUTTON_SPINNING.getId()));
            }
        }
    }

    /**
     * The Call to Arms indicator, left click: take the banner down
     */
    public void cancelCallToArms() {
        state.stateManager.getState(GameClientState.class).getGameClientService().cancelCallToArms();
    }

    /**
     * The Call to Arms indicator, right click: zoom to the banner
     */
    public void zoomToCallToArms() {
        Entity banner = getRaisedBanner();
        if (banner != null) {
            zoomToPosition(banner.get(Position.class).position);
        }
    }

    /**
     * Like the original, the indicator shows while our banner waves on the
     * map, not while it rises, goes down or is in the hand
     */
    private void updateCallToArms() {
        if (callToArmsBanners == null || screen == null) {
            return;
        }
        callToArmsBanners.applyChanges();
        Element indicator = screen.findElementById("callToArms");
        boolean raised = getRaisedBanner() != null;
        if (indicator != null && indicator.isVisible() != raised) {
            indicator.setVisible(raised);
        }
    }

    private Entity getRaisedBanner() {
        if (callToArmsBanners == null) {
            return null;
        }
        for (Entity banner : callToArmsBanners) {
            if (banner.get(CallToArms.class).isUp()
                    && banner.get(ObjectViewState.class).animState == ObjectViewState.GameObjectAnimState.ADDITIONAL_RESOURCE_1) {
                return banner;
            }
        }
        return null;
    }

    @Override
    public void zoomToEntity(EntityId entityId) {
        state.zoomToEntity(entityId, false);
    }

    @Override
    public void zoomToPosition(Vector3f position) {
        state.zoomToPosition(position, false);
    }

    @Override
    public void pickUpEntity(EntityId entityId) {
        state.pickUpEntity(entityId);
    }

    @Override
    public void workersAmount(String uiState) {
        WorkerAmountControl.State controlState = WorkerAmountControl.State.valueOf(uiState.toUpperCase());
        if (controlState != null) {
            Screen s = nifty.getScreen(SCREEN_HUD_ID);
            WorkerAmountControl cAmount = s.findNiftyControl("tab-workers", WorkerAmountControl.class);
            cAmount.setState(controlState);

            WorkerEqualControl cEqual = s.findNiftyControl("tab-workers-equal", WorkerEqualControl.class);
            cEqual.setState(controlState);

            Element e = s.findElementById("tab-creature-content");
            for (Element element : e.getChildren()) {
                element.getControl(CreatureCardControl.class).setState(controlState);
            }
        }
    }

    @Override
    public void quitToMainMenu() {
        state.quitToMainMenu();
    }

    @Override
    public void quitToDebriefing() {
        state.quitToDebriefing();
    }

    @Override
    public void quitToOS() {
        state.quitToOS();
    }

    @Override
    public void bind(Nifty nifty, Screen screen) {
        this.nifty = nifty;
        this.screen = screen;

        new ControlDefinitionBuilder(ResearchEffectControl.CONTROL_NAME) {
            {
                controller(ResearchEffectControl.class.getName());
            }
        }.registerControlDefintion(nifty);
    }

    @Override
    public void onStartScreen() {
        setScreen(nifty.getCurrentScreen());

        switch (screen.getScreenId()) {
            case SCREEN_HUD_ID: {

                // Leaving a possessed creature asks for the HUD, and the end of the level takes it down before it shows
                if (state == null) {
                    break;
                }

                if (initHud) {

                    // Init the HUD items
                    initHud = false;
                    initHudItems(entityData);
                }
                initPayDayRing();

                // The heart's and the pay day's hints show values, so they ask for their text each time they show
                screen.findElementById("heartHint").setUserData(SimpleHintEx.HINT_TEXT_SUPPLIER,
                        (Supplier<String>) () -> getTooltipText("2140"));
                screen.findElementById("payDayHint").setUserData(SimpleHintEx.HINT_TEXT_SUPPLIER,
                        (Supplier<String>) () -> getTooltipText("2144"));

                break;
            }
            case SCREEN_POSSESSION_ID:
                initPossessionScreen(state.getPossessionCreature());
                showMana(screen, state.getPlayer().getMana(), state.getPlayer().getManaLoose(),
                        state.getPlayer().getManaGain());
                break;

            case SCREEN_CINEMATIC_ID:
                Label text = screen.findNiftyControl("speechText", Label.class);
                text.setText(cinematicText);
                break;
        }
    }

    /**
     * Fills the possession screen with the details of the possessed creature
     */
    private void initPossessionScreen(Creature creature) {
        if (creature == null) {

            // The screen transition ends asynchronously, possession may already be over
            return;
        }

        Element contentPanel = screen.findElementById("creature-icon");
        if (contentPanel != null) {

            // The previous possession's icon
            for (Element element : contentPanel.getChildren()) {
                element.markForRemoval();
            }
            createCreatureIcon(creature.getIcon1Resource().getName()).build(contentPanel);
        }

        initPossessionFilter(creature);
        initPossessionAbilities(creature);
        initPossessionAttacks(creature);
        updatePossessionSelectedItem(possessionAction);
    }

    private void initPossessionFilter(Creature creature) {
        Element contentPanel = screen.findElementById("creature-filter");
        if (contentPanel == null) {
            return;
        }

        setPossessionFilterImage(contentPanel, PossessionMasks.forCreature(creature));
        possessionGammaEffect = creature.getFirstPersonGammaEffect();
        contentPanel.getRenderer(PanelRenderer.class).setBackgroundColor(new Color(0, 0, 0, 0));

        // Revealed once the camera has entered the creature, see showPossessionFilter
        state.app.enqueue(() -> contentPanel.hide());
    }

    /**
     * The image element is kept and only re-pointed, removing elements loses
     * the image on the next possession
     */
    private void setPossessionFilterImage(Element filterPanel, String filterImageName) {
        List<Element> filterChildren = filterPanel.getChildren();
        Element filterImage = filterChildren.isEmpty() ? null : filterChildren.get(0);
        if (filterImageName == null) {
            if (filterImage != null) {
                state.app.enqueue(() -> filterImage.hide());
            }
        } else if (filterImage == null) {
            new ImageBuilder() {
                {
                    filename(filterImageName);
                }
            }.build(filterPanel);
        } else {
            filterImage.getRenderer(ImageRenderer.class).setImage(nifty.createImage(filterImageName, false));
            // skipcq: JAVA-W1062
            state.app.enqueue(() -> filterImage.show());
        }
    }

    private void initPossessionAbilities(Creature creature) {
        Element contentPanel = screen.findElementById("creature-abilities");
        if (contentPanel == null) {
            return;
        }

        // The previous possession's icons
        for (Element element : contentPanel.getChildren()) {
            element.markForRemoval();
        }

        String ability = getAbilityResourceName(creature.getFirstPersonSpecialAbility1());
        if (ability != null) {
            createCreatureAbilityIcon(ability, 1).build(contentPanel);
        }

        ability = getAbilityResourceName(creature.getFirstPersonSpecialAbility2());
        if (ability != null) {
            createCreatureAbilityIcon(ability, 2).build(contentPanel);
        }
    }

    private void initPossessionAttacks(Creature creature) {
        Element contentPanel = screen.findElementById("creature-attacks");
        if (contentPanel == null) {
            return;
        }

        for (Element element : contentPanel.getChildren()) {

            // The new icon has the same id, it is only found when the old one is gone
            element.markForRemoval(() -> updatePossessionSelectedItem(possessionAction));
        }

        createCreatureMeleeIcon(creature.getFirstPersonMeleeResource().getName()).build(contentPanel);

        // The spells the creature has at its level, the keys pick them in the creature's order
        WatchedEntity target = watchPossessedCreature();
        CreatureExperience experience = target != null ? target.get(CreatureExperience.class) : null;
        int level = experience != null ? experience.level : 1;
        possessedCreatureLevelShown = level;
        int index = 1;
        for (Creature.Spell spell : creature.getSpells()) {
            if (spell.getLevelAvailable() <= level) {
                createCreatureSpellIcon(state.getKwdFile().getCreatureSpellById(spell.getCreatureSpellId()), index).build(contentPanel);
            }
            index++;
        }
    }

    @Override
    public void onEndScreen() {
        battleAlarm.stop();
    }

    @NiftyEventSubscriber(id = "tabs-hud")
    public void onTabChange(String id, TabSelectedEvent event) {
        updateSelectedItem(state.getInteractionState());
        if ("tab-creature".equals(event.getTab().getId())) {
            buttonFlasher.stop(HudButtonFlasher.CREATURE_TAB);
        }
        Tab tab = event.getTab();
        if (tab instanceof CustomTabControl) {
            String sound = ((CustomTabControl) event.getTab()).getSound();
            this.playButtonSound(sound);
        }
        reapplyIconEffects();
    }

    void setLevelResource(String resource) {
        String levelResource = "Interface/Texts/".concat(resource);
        try {
            nifty.addResourceBundle("level", Main.getResourceBundle(levelResource));
        } catch (Exception ex) {
            logger.log(Level.WARNING, "Failed to load the level dictionary!", ex);
        }
    }

    protected void initHud(EntityData entityData) {
        Screen hud = nifty.getScreen(SCREEN_HUD_ID);

        // Load the HUD, the screen stays in memory from level to level but each level starts on the first tab
        initHud = true;
        hud.findNiftyControl("tabs-hud", CustomTabGroupControl.class).resetSelectedTab();
        this.entityData = entityData;

        nifty.gotoScreen(IPlayerScreenController.SCREEN_HUD_ID);

        hud.layoutLayers();
    }

    /** Right-click camera navigation uses only the replicated client rooms. */
    public void cycleRoom(String roomId) {
        if (state != null) {
            state.cycleRoom(Short.parseShort(roomId));
        }
    }

    public void setPause(boolean paused) {
        // skipcq: JAVA-W1062
        nifty.getScreen(SCREEN_HUD_ID).findElementById("optionsMenu").setVisible(paused);
    }

    public Element getGuiConstraint() {
        Element middle = nifty.getScreen(SCREEN_HUD_ID).findElementById("middle");
        return middle;
    }

    public Label getTooltip() {
        if (tooltip == null) {
            tooltip = nifty.getScreen(SCREEN_HUD_ID).findNiftyControl("tooltip", Label.class);
        }

        return tooltip;
    }

    public Console getConsole() {
        return nifty.getScreen(SCREEN_HUD_ID).findNiftyControl("console", Console.class);
    }

    public Element getMessages() {
        return nifty.getScreen(SCREEN_HUD_ID).findElementById("systemMessages");
    }

    /**
     * Sets a level based text as cinematic text (subtitles)
     *
     * @param textId the text id from the dict
     * @param introduction is introduction
     * @param pathId
     */
    public void setCinematicText(int textId, boolean introduction, int pathId) {
        setCinematicText(String.format("${level.%d}", textId - 1));
    }

    /**
     * Sets a general text as cinematic text (subtitles)
     *
     * @param textId id taken from the main bundle
     */
    public void setCinematicText(int textId) {
        setCinematicText(Utils.getMainTextResourceBundle().getString(Integer.toString(textId)));
    }

    private void setCinematicText(String text) {
        Label label = nifty.getScreen(SCREEN_CINEMATIC_ID).findNiftyControl("speechText", Label.class);
        if (!text.equals(cinematicText)) {
            cinematicTextTime = 0; // Showing the same text again does not restart the scroll
        }
        cinematicText = text;
        label.setText(cinematicText);
    }

    private void setScreen(Screen screen) {
        this.screen = screen;
    }

    public void goToScreen(String screen) {
        nifty.gotoScreen(screen);
    }

    /**
     * Shows the prepared first person filter of the possessed creature. Called
     * only after the camera has entered the creature, not when the possession
     * screen starts.
     */
    public void showPossessionFilter() {
        // Nifty must be touched from the render thread, enqueued so that it
        // also stays in order with resetPossessionFilter
        state.app.enqueue(() -> {
            Element filter = nifty.getScreen(SCREEN_POSSESSION_ID).findElementById("creature-filter");
            if (filter != null) {
                // skipcq: JAVA-W1062
                filter.show();
                stopPossessionGamma();
                if (PossessionGamma.isSupported(possessionGammaEffect)
                        && possessionGammaEffect != Creature.GammaEffect.NORMAL) {
                    possessionGamma = new PossessionGamma(state.app.getAssetManager());
                    possessionGamma.setEffect(possessionGammaEffect);
                    state.app.getGuiViewPort().addProcessor(possessionGamma);
                }
            }
        });
    }

    /**
     * Hides the first person filter image and clears the gamma tint of the
     * possessed creature, so they don't linger after possession. The image
     * element itself is kept, it is re-pointed on the next possession.
     */
    public void resetPossessionFilter() {
        state.app.enqueue(() -> {
            stopPossessionGamma();
            Element filter = nifty.getScreen(SCREEN_POSSESSION_ID).findElementById("creature-filter");
            if (filter == null) {
                return;
            }

            filter.hide();
            filter.getRenderer(PanelRenderer.class).setBackgroundColor(new Color(0, 0, 0, 0));
        });
    }

    /**
     * Focus active Action element on GUI
     *
     * @param action
     */
    protected void updatePossessionSelectedItem(PossessionInteractionState.Action action) {
        possessionAction = action;
        Element element = nifty.getScreen(SCREEN_POSSESSION_ID).findElementById("creature-" + possessionAction.toString().toLowerCase());
        if (element != null) {
            element.setFocus();
        }
    }

    /**
     * Initializes the HUD items, such as buildings, spells etc. to level
     * initials
     */
    private void initHudItems(EntityData entityData) {
        Screen hud = nifty.getScreen(SCREEN_HUD_ID);

        // Stretch the background image to the height of the panel, and repeat it across the width
        Element panel = hud.findElementById("bottomBackgroundPanel");
        panel.getRenderer(ImageRenderer.class).getImage().setImageMode(
                new CompoundImageMode(new FullImageAreaProvider(), new FitHeightRepeatStrategy()));

//        PlayerManaControl manaControl = state.getPlayer().getManaControl();
//        if (manaControl != null) {
        //manaControl.addListener(hud.findNiftyControl("mana", Label.class), PlayerManaControl.Type.CURRENT);
        // manaControl.addListener(hud.findNiftyControl("manaGet", Label.class), PlayerManaControl.Type.GAIN);
        //manaControl.addListener(hud.findNiftyControl("manaLose", Label.class), PlayerManaControl.Type.LOSE);
//        }
        hud.findNiftyControl("mana", Label.class).setText(Integer.toString(state.getPlayer().getMana()));
        hud.findNiftyControl("manaGet", Label.class).setText(Integer.toString(state.getPlayer().getManaGain()));
        hud.findNiftyControl("manaLose", Label.class).setText(Integer.toString(state.getPlayer().getManaLoose()));

        if (state.getGoldControl() != null) {
            // state.getGoldControl().addListener(hud.findNiftyControl("gold", Label.class));
        }
        hud.findNiftyControl("gold", Label.class).setText(Integer.toString(state.getPlayer().getGold()));

        // Player creatures
        Element creatureTab = hud.findElementById("tab-creature");
        final Element creaturePanel = creatureTab.findElementById("tab-creature-content");
        removeAllChildElements(creaturePanel);

        // Player creatures, workers, we always recreate this
        final Element workersPanel = creatureTab.findElementById("tab-creature-container");
        Element element = workersPanel.findElementById("tab-workers");
        if (element != null) {
            element.markForRemoval();
        }
        ControlBuilder cb = new ControlBuilder("workerAmount") {
            {
                parameter("creatureId", Integer.toString(state.getKwdFile().getImp().getCreatureId()));
                id("tab-workers");
            }
        };
        element = cb.build(workersPanel, 0);
        WorkerAmountControl workerAmountControl = element.getControl(WorkerAmountControl.class);

        // Player creatures, the controller
        creatureCardManager = new CreatureCardManager(state.getKwdFile(), entityData, creaturePanel,
                creatureTab.findControl("tab-creature-scroll", CreaturePortraitScrollControl.class),
                workerAmountControl, hud, state.getPlayer().getId());
        if (payDayClocks != null) {
            payDayClocks.release();
        }
        payDayClocks = entityData.getEntities(new FieldFilter(Owner.class, "ownerId", state.getPlayer().getId()),
                PayDayClock.class, Owner.class);
        battleButton = nifty.getScreen(SCREEN_HUD_ID).findElementById("battleButton");
        battles = entityData.getEntities(Battle.class);
        showBattleButton();
        callToArmsBanners = entityData.getEntities(new FieldFilter(Owner.class, "ownerId", state.getPlayer().getId()),
                CallToArms.class, ObjectViewState.class, Position.class, Owner.class);

        // Keeper spell recharge, a cast that is already in the set is not tracked, the changes are
        spellCasts = entityData.getEntities(new FieldFilter(KeeperSpellCast.class, "keeperId", state.getPlayer().getId()), KeeperSpellCast.class);
        // Rooms
//        state.getRoomControl().addRoomAvailabilityListener(new PlayerRoomControl.IRoomAvailabilityListener() {
//
//            @Override
//            public void onChange() {
//                populateRoomTab();
//            }
//        });
        populateRoomTab();
        // Spells
//        state.getSpellControl().addPlayerSpellListener(new PlayerSpellListener() {
//            @Override
//            public void onAdded(PlayerSpell spell) {
//                populateSpellTab();
//            }
//
//            @Override
//            public void onRemoved(PlayerSpell spell) {
//                populateSpellTab();
//            }
//
//            @Override
//            public void onResearchStatusChanged(PlayerSpell spell) {
//                // FIXME: implement properly
//                populateSpellTab();
//            }
//        });
        populateSpellTab();
        populateManufactureTab();
//        FlowLayoutControl contentPanel = hud.findElementById("tab-workshop-content").getControl(FlowLayoutControl.class);
//        contentPanel.removeAll();
//        for (final Door door : state.getAvailableDoors()) {
//            contentPanel.addElement(createDoorIcon(door));
//        }
//        for (final Trap trap : state.getAvailableTraps()) {
//            contentPanel.addElement(createTrapIcon(trap));
//        }

        // DK II opens the objective box by itself at the start of a level that sets this flag (0x419180)
        GameLevel gameLevel = state.stateManager.getState(GameClientState.class).getLevelData().getGameLevel();
        if (gameLevel.getLvlFlags().contains(GameLevel.LevFlag.AUTO_OBJECTIVE_BOX)) {
            showObjective(hud.findElementById("objective"));
        }
    }

    public void setGold(int gold) {
        updateRoomAffordability(gold);
        showGold();
        if (state != null) {
            updateWorkshopAvailability();
        }
    }

    /**
     * Darkens the room icons that the player doesn't have enough gold to
     * build a single tile of
     *
     * @param gold the gold the player has
     */
    private void updateRoomAffordability(int gold) {
        this.gold = gold;
        if (state == null) {
            // The HUD has been taken down, the level has ended
            return;
        }
        Screen hud = nifty.getScreen(SCREEN_HUD_ID);
        for (ResearchableEntity room : state.getAvailableRoomsToBuild()) {
            if (!room.isDiscovered()) {
                continue;
            }
            Element icon = hud.findElementById("room_" + room.getId());
            if (icon == null) {
                continue;
            }
            boolean unaffordable = state.getKwdFile().getRoomById(room.getId()).getCost() > gold;
            if (unaffordable == unaffordableRooms.contains(icon)) {
                continue;
            }
            if (unaffordable) {
                unaffordableRooms.add(icon);
                icon.startEffect(EffectEventId.onCustom, null, "unaffordable");
            } else {
                unaffordableRooms.remove(icon);
                icon.stopEffect(EffectEventId.onCustom);
                if (icon == selectedButton) {
                    icon.startEffect(EffectEventId.onCustom, null, "select");
                }
            }
        }
    }

    public void setMana(int mana, int manaLoose, int manaGain) {

        // The possession screen shows the mana too. Nifty binds the labels of a screen when it first starts, a
        // screen that hasn't started yet gets the mana then
        for (String screenId : new String[]{SCREEN_HUD_ID, SCREEN_POSSESSION_ID}) {
            Screen manaScreen = nifty.getScreen(screenId);
            if (manaScreen.isBound()) {
                showMana(manaScreen, mana, manaLoose, manaGain);
            }
        }
        updateSpellAffordability(mana - manaLoose);
    }

    private static void showMana(Screen manaScreen, int mana, int manaLoose, int manaGain) {
        manaScreen.findNiftyControl("mana", Label.class).setText(Integer.toString(mana));
        manaScreen.findNiftyControl("manaGet", Label.class).setText(Integer.toString(manaGain));
        manaScreen.findNiftyControl("manaLose", Label.class).setText(Integer.toString(manaLoose));
    }

    /**
     * Darkens the spell icons that the player doesn't have enough mana to cast
     *
     * @param availableMana mana available for casting
     */
    /**
     * Get the mana cost of casting a keeper spell, as the server will charge it
     *
     * @param keeperSpell the spell
     * @return the mana cost
     */
    public int getSpellManaCost(KeeperSpell keeperSpell) {
        int impCount = creatureCardManager != null ? creatureCardManager.getImpCount() : 0;
        return KeeperSpellCost.getManaCost(keeperSpell, impCount,
                (int) state.getKwdFile().getVariables().get(Variable.MiscVariable.MiscType.MINIMUM_IMP_THRESHOLD).getValue());
    }

    private void updateSpellAffordability(int availableMana) {
        if (state == null) {
            // The HUD has been taken down, the level has ended
            return;
        }
        Screen hud = nifty.getScreen(SCREEN_HUD_ID);
        for (ResearchableEntity spell : state.getAvailableKeeperSpells()) {
            if (!spell.isDiscovered()) {
                continue;
            }
            KeeperSpell keeperSpell = state.getKwdFile().getKeeperSpellById(spell.getId());
            Element icon = hud.findElementById("spell_" + keeperSpell.getKeeperSpellId());
            if (icon == null) {
                continue;
            }
            boolean unaffordable = getSpellManaCost(keeperSpell) > availableMana;
            if (unaffordable == unaffordableSpells.contains(icon)) {
                continue;
            }
            if (unaffordable) {
                unaffordableSpells.add(icon);
                icon.startEffect(EffectEventId.onCustom, null, "unaffordable");
            } else {
                unaffordableSpells.remove(icon);
                icon.stopEffect(EffectEventId.onCustom);
                if (icon == selectedButton) {
                    icon.startEffect(EffectEventId.onCustom, null, "select");
                }
            }
        }
    }

    /**
     * Nifty saves the effects of a tab when it is hidden and starts them again
     * when the tab is shown, even the ones that were stopped in between. Gives
     * the room, spell, door and trap icons their effects again so that an icon
     * that was lit while its tab was hidden doesn't come back dark.
     */
    private void reapplyIconEffects() {
        if (state == null) {
            return;
        }
        Screen hud = nifty.getScreen(SCREEN_HUD_ID);
        for (ResearchableEntity room : state.getAvailableRoomsToBuild()) {
            if (room.isDiscovered()) {
                reapplyIconEffects(hud.findElementById("room_" + room.getId()), unaffordableRooms);
            }
        }
        for (ResearchableEntity spell : state.getAvailableKeeperSpells()) {
            if (spell.isDiscovered()) {
                KeeperSpell keeperSpell = state.getKwdFile().getKeeperSpellById(spell.getId());
                reapplyIconEffects(hud.findElementById("spell_" + keeperSpell.getKeeperSpellId()), unaffordableSpells);
            }
        }
        for (ResearchableEntity door : state.getAvailableDoors()) {
            if (door.isDiscovered()) {
                Element icon = hud.findElementById("door_" + state.getKwdFile().getDoorById(door.getId()).getDoorId());
                reapplyIconEffects(icon, workshopIconTints.get(icon));
            }
        }
        for (ResearchableEntity trap : state.getAvailableTraps()) {
            if (trap.isDiscovered()) {
                Element icon = hud.findElementById("trap_" + state.getKwdFile().getTrapById(trap.getId()).getTrapId());
                reapplyIconEffects(icon, workshopIconTints.get(icon));
            }
        }
    }

    private void reapplyIconEffects(Element icon, Set<Element> unaffordableIcons) {
        reapplyIconEffects(icon, unaffordableIcons.contains(icon) ? "unaffordable" : null);
    }

    private void reapplyIconEffects(Element icon, String tint) {
        if (icon == null) {
            return;
        }
        icon.stopEffect(EffectEventId.onCustom);
        if (tint != null) {
            icon.startEffect(EffectEventId.onCustom, null, tint);
        } else if (icon == selectedButton) {
            icon.startEffect(EffectEventId.onCustom, null, "select");
        }
    }

    /**
     * Shows the recharge of the keeper spells the same way DK II does: a
     * translucent white pie over the icon that shrinks as the spell recharges.
     * The client has no game timer, so the time left is counted down from the
     * moment a changed {@link KeeperSpellCast} arrives, not while paused.
     *
     * @param tpf time per frame
     */
    private void updateSpellRecharge(float tpf) {
        if (spellCasts == null) {
            return;
        }
        if (spellCasts.applyChanges()) {
            for (Set<Entity> entities : List.of(spellCasts.getAddedEntities(), spellCasts.getChangedEntities())) {
                for (Entity entity : entities) {
                    short spellId = entity.get(KeeperSpellCast.class).keeperSpellId;
                    spellRechargeLeft.put(spellId, state.getKwdFile().getKeeperSpellById(spellId).getRechargeTime());
                }
            }
        }
        boolean paused = state.isPaused();
        for (Iterator<Map.Entry<Short, Float>> it = spellRechargeLeft.entrySet().iterator(); it.hasNext();) {
            Map.Entry<Short, Float> entry = it.next();
            float left = paused ? entry.getValue() : entry.getValue() - tpf;
            setSpellRecharge(entry.getKey(), left);
            if (left <= 0) {
                it.remove();
            } else {
                entry.setValue(left);
            }
        }
    }

    private void setSpellRecharge(short spellId, float secondsLeft) {
        Element recharge = nifty.getScreen(SCREEN_HUD_ID).findElementById("recharge_" + spellId);
        if (recharge != null) {
            recharge.getControl(ResearchEffectControl.class).setResearch(Math.max(0, secondsLeft) / state.getKwdFile().getKeeperSpellById(spellId).getRechargeTime());
        }
    }

    public void populateManufactureTab() {
        Screen hud = nifty.getScreen(SCREEN_HUD_ID);
        FlowLayoutControl contentPanel = hud.findElementById("tab-workshop-content").getControl(FlowLayoutControl.class);
        contentPanel.removeAll();
        for (final ResearchableEntity door : state.getAvailableDoors()) {
            Element element = contentPanel.addElement(createDoorIcon(door));
            setResearchEffect(door, element);
        }
        for (final ResearchableEntity trap : state.getAvailableTraps()) {

            // DK II leaves out the traps that only doors fire (Magic Door, Spare Door), they are not built on their own
            if (state.getKwdFile().getTrapById(trap.getId()).getFlags().contains(Trap.TrapFlag.DOOR_TRAP)) {
                continue;
            }
            Element element = contentPanel.addElement(createTrapIcon(trap));
            setResearchEffect(trap, element);
        }
        workshopIconTints.clear();
        updateWorkshopAvailability();
    }

    /**
     * Tints the trap and door icons as DKII.EXE does (0x412FC0): 0x808080
     * while the player has no Workshop to manufacture them in, and 0x646464
     * while it doesn't have the gold a blueprint takes (door +0x8F, trap
     * +0x92). The Workshop tint is set last, so it wins when both apply.
     */
    private void updateWorkshopAvailability() {
        Screen hud = nifty.getScreen(SCREEN_HUD_ID);
        boolean hasWorkshop = state.hasWorkshop();
        int gold = state.getPlayer().getGold();
        CustomTabGroupControl tabs = hud.findNiftyControl("tabs-hud", CustomTabGroupControl.class);
        CustomTabControl workshop = hud.findNiftyControl("tab-workshop", CustomTabControl.class);
        if (tabs != null && workshop != null) {
            tabs.setTabDimmed(workshop, !hasWorkshop);
        }
        for (ResearchableEntity door : state.getAvailableDoors()) {
            if (door.isDiscovered()) {
                Door data = state.getKwdFile().getDoorById(door.getId());
                updateWorkshopIcon(hud.findElementById("door_" + data.getDoorId()), getWorkshopTint(hasWorkshop, data.getGoldCost() > gold));
            }
        }
        for (ResearchableEntity trap : state.getAvailableTraps()) {
            if (trap.isDiscovered()) {
                Trap data = state.getKwdFile().getTrapById(trap.getId());
                updateWorkshopIcon(hud.findElementById("trap_" + data.getTrapId()), getWorkshopTint(hasWorkshop, data.getGoldCost() > gold));
            }
        }
    }

    private static String getWorkshopTint(boolean hasWorkshop, boolean unaffordable) {
        return !hasWorkshop ? "workshopless" : unaffordable ? "unaffordable" : null;
    }

    private void updateWorkshopIcon(Element icon, String tint) {
        if (icon == null || Objects.equals(tint, workshopIconTints.get(icon))) {
            return;
        }
        icon.stopEffect(EffectEventId.onCustom);
        if (tint != null) {
            workshopIconTints.put(icon, tint);
            icon.startEffect(EffectEventId.onCustom, null, tint);
        } else {
            workshopIconTints.remove(icon);
        }
        if (icon == selectedButton) {
            icon.startEffect(EffectEventId.onCustom, null, "select");
        }
    }

    /**
     * Sets research effect on top of the element if needed, the basic effect.
     * Not to be used for keeper spells
     *
     * @param researchableEntity the entity the element is for
     * @param element the Nifty element created for the entity
     */
    private void setResearchEffect(final ResearchableEntity researchableEntity, final Element element) {
        if (!researchableEntity.isDiscovered()) {
            ResearchEffectControl researchControl = new ControlBuilder(ResearchEffectControl.CONTROL_NAME) {
                {
                    parameter("color", Integer.toString(RESEARCH_COLOR.getRGB()));
                    parameter("image", "");
                }
            }.build(element).getControl(ResearchEffectControl.class);
            researchControl.initJme(state.app);
        }
    }

    /**
     * Populates the player spells tab
     */
    public void populateSpellTab() {
        Screen hud = nifty.getScreen(SCREEN_HUD_ID);
        FlowLayoutControl contentPanel = hud.findElementById("tab-spell-content").getControl(FlowLayoutControl.class);
        contentPanel.removeAll();
        for (final ResearchableEntity spell : state.getAvailableKeeperSpells()) {
            if (spell.getId() == ONE_SHOT_REAPER_SPELL_ID) {
                continue;
            }
            Element element = contentPanel.addElement(createSpellIcon(spell));
            if (!spell.isUpgraded()) {
                ResearchEffectControl researchControl = new ControlBuilder(ResearchEffectControl.CONTROL_NAME) {
                    {
                        parameter("color", spell.isDiscovered() ? "" : Integer.toString(RESEARCH_COLOR.getRGB()));
                        parameter("image", spell.isDiscovered() ? AssetUtils.getCanonicalAssetKey(AssetsConverter.TEXTURES_FOLDER + File.separator + "GUI/Icons/Gold_Frame.png") : "");
                    }
                }.build(element).getControl(ResearchEffectControl.class);
                researchControl.initJme(state.app);
            }
            KeeperSpell keeperSpell = state.getKwdFile().getKeeperSpellById(spell.getId());
            if (spell.isDiscovered() && keeperSpell.getRechargeTime() > 0) {
                new ControlBuilder(ResearchEffectControl.CONTROL_NAME) {
                    {
                        id("recharge_" + keeperSpell.getKeeperSpellId());
                        parameter("color", Integer.toString(RECHARGE_COLOR.getRGB()));
                        parameter("image", "");
                    }
                }.build(element).getControl(ResearchEffectControl.class).initJme(state.app);
                Float left = spellRechargeLeft.get(keeperSpell.getKeeperSpellId());
                if (left != null) {
                    setSpellRecharge(keeperSpell.getKeeperSpellId(), left);
                }
            }
        }
        unaffordableSpells.clear();
        updateSpellAffordability(state.getPlayer().getMana() - state.getPlayer().getManaLoose());
    }

    /**
     * Populates the player rooms tab
     */
    public void populateRoomTab() {
        Screen hud = nifty.getScreen(SCREEN_HUD_ID);
        FlowLayoutControl contentPanel = hud.findElementById("tab-room-content").getControl(FlowLayoutControl.class);
        contentPanel.removeAll();
        for (final ResearchableEntity room : state.getAvailableRoomsToBuild()) {
            Element element = contentPanel.addElement(createRoomIcon(room));
            setResearchEffect(room, element);
        }
        unaffordableRooms.clear();
        updateRoomAffordability(state.getPlayer().getGold());
    }

    /**
     * Deletes all children from element
     *
     * @param element parent
     */
    private void removeAllChildElements(Element element) {
        for (Element e : element.getChildren()) {
            e.markForRemoval();
        }
    }

    private void stopPossessionGamma() {
        if (possessionGamma != null) {
            if (state != null) state.app.getGuiViewPort().removeProcessor(possessionGamma);
            possessionGamma.cleanup();
            possessionGamma = null;
        }
    }

    // FIXME I doesn`t find resources to abilities
    private String getAbilityResourceName(Creature.SpecialAbility ability) {
        String name = null;
        switch (ability) {
            case HYPNOTISE:
                name = "GUI/Icons/1st-person/hypnotise-mode";
                break;
            case TURN_TO_BAT:
                name = "GUI/Icons/1st-person/bat-mode";
                break;
            case PICK_UP_WORKERS:
                // Throw_Imp-Mode
                // throw_book-mode
                name = "GUI/Icons/1st-person/throw-mode";
                break;
            case PRAY:
                name = "GUI/Icons/1st-person/pray-mode";
                break;
            case SNIPER_MODE:
                name = "GUI/Icons/1st-person/sniper-mode";
                break;
            case DISGUISE_N_STEAL:
                name = "GUI/Icons/1st-person/sneak-mode";
                break;
            case FLY:
            case PICK_LOCKS:
            case FEAR_ATTACK:
            case GHOST_POSESSION:
            case NONE:
                break;
        }
        return name;
    }

    public void updateEntityResearch(ResearchableEntity researchableEntity) {
        if (state == null) {
            // The HUD has been taken down, the level has ended
            return;
        }
        String itemId = getItemTypeId(researchableEntity);
        Element researchableButton = nifty.getScreen(SCREEN_HUD_ID).findElementById(itemId);
        if (researchableButton != null) {
            ResearchEffectControl researchControl = researchableButton.getControl(ResearchEffectControl.class);
            if (researchControl != null) {
                float percentage = (float) researchableEntity.getResearch() / PlayerResearchControl.getResearchPoints(state.getKwdFile(), researchableEntity);
                researchControl.setResearch(percentage);
            }
        }
    }

    private String getItemTypeId(ResearchableEntity researchableEntity) {
        String prefix = null;
        switch (researchableEntity.getResearchableType()) {
            case SPELL: {
                prefix = "spell_";
                break;
            }
            case TRAP: {
                prefix = "trap_";
                break;
            }
            case DOOR: {
                prefix = "door_";
                break;
            }
            case ROOM: {
                prefix = "room_";
                break;
            }
            default:
                throw new IllegalArgumentException("Invalid type!");
        }

        return prefix + researchableEntity.getId();
    }

    protected void updateSelectedItem(PlayerInteractionState.InteractionState state) {
        if (selectedButton != null) {
            selectedButton.stopEffect(EffectEventId.onCustom);
            if (unaffordableSpells.contains(selectedButton) || unaffordableRooms.contains(selectedButton)) {
                selectedButton.startEffect(EffectEventId.onCustom, null, "unaffordable");
            } else if (workshopIconTints.containsKey(selectedButton)) {
                selectedButton.startEffect(EffectEventId.onCustom, null, workshopIconTints.get(selectedButton));
            }
        }

        String itemId = state.getType().toString().toLowerCase() + "_" + state.getItemId();
        selectedButton = nifty.getScreen(SCREEN_HUD_ID).findElementById(itemId);
        if (selectedButton != null) {
            selectedButton.startEffect(EffectEventId.onCustom, null, "select");
        }
    }

    private ImageBuilder createCreatureAbilityIcon(final String name, final int index) {

        return new ImageBuilder() {
            {
                valignCenter();
                marginRight("6px");
                focusable(true);
                id("creature-ability_" + index);
                filename(AssetUtils.getCanonicalAssetKey(AssetsConverter.TEXTURES_FOLDER
                        + File.separator + name + ".png"));
                width("64px");
                height("64px");
                valignCenter();
                onFocusEffect(new EffectBuilder("imageOverlay") {
                    {
                        effectParameter("filename", AssetUtils.getCanonicalAssetKey(AssetsConverter.TEXTURES_FOLDER
                                + File.separator + "GUI/Icons/selected-creature.png"));
                        post(true);
                    }
                });
            }
        };
    }

    private ImageBuilder createCreatureIcon(final String name) {
        return new ImageBuilder() {
            {
                filename(AssetUtils.getCanonicalAssetKey(AssetsConverter.TEXTURES_FOLDER
                        + File.separator + name + ".png"));
                width("64px");
                height("64px");
                valignCenter();
            }
        };
    }

    private ImageBuilder createCreatureMeleeIcon(final String name) {
        return new ImageBuilder() {
            {
                filename(AssetUtils.getCanonicalAssetKey(AssetsConverter.TEXTURES_FOLDER
                        + File.separator + name + ".png"));
                width("64px");
                height("64px");
                valignCenter();
                marginLeft("6px");
                focusable(true);
                id("creature-melee");
                onFocusEffect(new EffectBuilder("imageOverlay") {
                    {
                        effectParameter("filename", AssetUtils.getCanonicalAssetKey(AssetsConverter.TEXTURES_FOLDER
                                + File.separator + "GUI/Icons/selected-creature.png"));
                        post(true);
                    }
                });
            }
        };
    }

    private ImageBuilder createCreatureSpellIcon(final CreatureSpell cs, final int index) {
        return new ImageBuilder() {
            {
                filename(AssetUtils.getCanonicalAssetKey(AssetsConverter.TEXTURES_FOLDER
                        + File.separator + cs.getGuiIcon().getName() + ".png"));
                width("64px");
                height("64px");
                valignCenter();
                marginLeft("6px");
                focusable(true);
                id("creature-spell_" + index);
                onFocusEffect(new EffectBuilder("imageOverlay") {
                    {
                        effectParameter("filename", AssetUtils.getCanonicalAssetKey(AssetsConverter.TEXTURES_FOLDER
                                + File.separator + "GUI/Icons/selected-spell.png"));
                        post(true);
                    }
                });
            }
        };
    }

    private ControlBuilder createRoomIcon(final ResearchableEntity roomInfo) {
        Room room = state.getKwdFile().getRoomById(roomInfo.getId());
        if (roomInfo.isDiscovered()) {
            String tip = roomIconTextParser.parseText(Utils.getMainTextResourceBundle().getString(Integer.toString(room.getGeneralDescriptionStringId())), room);
            String hint = roomIconTextParser.parseText(Utils.getMainTextResourceBundle().getString("1783"), room);

            ControlBuilder icon = createIcon(room.getRoomId(), "room", room.getGuiIcon(), tip,
                    hint, true, false);
            icon.interactOnSecondaryClick("cycleRoom(" + room.getRoomId() + ")");
            return icon;
        }

        return createIcon(room.getId(),
                "room", "gui\\rooms\\tba", null, null, false, false);
    }

    private ControlBuilder createSpellIcon(final ResearchableEntity spell) {
        KeeperSpell keeperSpell = state.getKwdFile().getKeeperSpellById(spell.getId());
        if (spell.isDiscovered()) {
            String tip = spellIconTextParser.parseText(Utils.getMainTextResourceBundle().getString(Integer.toString(keeperSpell.getGeneralDescriptionStringId())), keeperSpell, spell);
            String hint = spellIconTextParser.parseText(Utils.getMainTextResourceBundle().getString("1785"), keeperSpell, spell);

            return createIcon(keeperSpell.getKeeperSpellId(), "spell", spell.isUpgraded() ? keeperSpell.getGuiIcon().getName() + "-2" : keeperSpell.getGuiIcon().getName(), tip, hint, true, spell.isUpgraded());
        }
        return createIcon(keeperSpell.getKeeperSpellId(),
                "spell", "gui\\spells\\s-tba", null, null, false, false);
    }

    /** Right-click navigation is separate from selecting an item for placement. */
    public void cycleDoor(String doorId) {
        state.cycleDoor(Short.parseShort(doorId));
    }

    public void cycleTrap(String trapId) {
        state.cycleTrap(Short.parseShort(trapId));
    }

    private ControlBuilder createDoorIcon(final ResearchableEntity doorInfo) {
        Door door = state.getKwdFile().getDoorById(doorInfo.getId());
        if (doorInfo.isDiscovered()) {
            Trap trap = state.getKwdFile().getTrapById(door.getTrapTypeId());
            String tip = doorIconTextParser.parseText(Utils.getMainTextResourceBundle().getString(Integer.toString(door.getGeneralDescriptionStringId())), door, trap);
            String hint = doorIconTextParser.parseText(Utils.getMainTextResourceBundle().getString("1783"), door, trap);

            ControlBuilder icon = createIcon(door.getDoorId(), "door", door.getGuiIcon(), tip, hint, true, false);
            icon.interactOnSecondaryClick("cycleDoor(" + door.getDoorId() + ")");
            return icon;
        }

        return createIcon(door.getId(),
                "door", "gui\\traps\\w-tba", null, null, false, false);
    }

    private ControlBuilder createTrapIcon(final ResearchableEntity trapInfo) {
        Trap trap = state.getKwdFile().getTrapById(trapInfo.getId());
        if (trapInfo.isDiscovered()) {
            String tip = trapIconTextParser.parseText(Utils.getMainTextResourceBundle().getString(Integer.toString(trap.getGeneralDescriptionStringId())), trap);
            String hint = trapIconTextParser.parseText(Utils.getMainTextResourceBundle().getString("1783"), trap);

            ControlBuilder icon = createIcon(trap.getTrapId(), "trap", trap.getGuiIcon(), tip, hint, true, false);
            icon.interactOnSecondaryClick("cycleTrap(" + trap.getTrapId() + ")");
            return icon;
        }

        return createIcon(trap.getId(),
                "trap", "gui\\traps\\w-tba", null, null, false, false);
    }

    public ControlBuilder createIcon(final int id, final String type, final ArtResource guiIcon, final String tooltip, final String hint, final boolean allowSelect, final boolean hilightGold) {
        return createIcon(id, type, guiIcon.getName(), tooltip, hint, allowSelect, hilightGold);
    }

    public ControlBuilder createIcon(final int id, final String type, final String guiIcon, final String tooltip, final String hint, final boolean allowSelect, final boolean hilightGold) {
        ControlBuilder cb = new GuiIconBuilder(type + "_" + id,
                AssetUtils.getCanonicalAssetKey(AssetsConverter.TEXTURES_FOLDER + File.separator + guiIcon + ".png"),
                AssetUtils.getCanonicalAssetKey(AssetsConverter.TEXTURES_FOLDER + File.separator + (hilightGold ? "GUI/Icons/Hilight-2.png" : "GUI/Icons/hilight.png")),
                AssetUtils.getCanonicalAssetKey(AssetsConverter.TEXTURES_FOLDER + File.separator + "GUI/Icons/selected-" + type + ".png"),
                hint != null ? hint : "",
                tooltip != null ? tooltip : "",
                "select(" + type + ", " + id + ")");
        if (!allowSelect) {
            cb.parameter("enabled", Boolean.toString(false));
        }
        return cb;
    }

    @Override
    public void playSound(String category, String id) {
        SoundHandle soundHandler = NiftyUtils.getSoundHandler(nifty, category, Integer.parseInt(id));
        if (soundHandler != null) {
            soundHandler.play();
        }
    }

    @Override
    public void playButtonSound(String category) {
        this.playSound(category, String.valueOf(GlobalType.GUI_BUTTON_CKICK.getId()));
    }

    /**
     * Simple class to handle the population, methods and updates of the
     * creature cards and worker amounts
     */
    private final class CreatureCardManager {

        private final IKwdFile kwdFile;
        private final EntityData entityData;
        private final EntitySet playerCreatureEntities;
        private final Element creaturePanel;
        private final CreaturePortraitScrollControl portraitScroll;
        private final WorkerAmountControl workerAmountControl;
        private final Screen hud;
        private final short impId;
        private int impCount;

        private final Map<EntityId, WatchedEntity> creatureEntities = new LinkedHashMap<>();
        private final Map<EntityId, Short> creatureIdsByEntityIds = new HashMap<>();
        private final Map<Short, Set<EntityId>> creaturesByTypes = new LinkedHashMap<>();
        private final Map<Short, CreatureCardControl> creatureCardControls = new LinkedHashMap<>();
        private final CreatureCardEventListener creatureCardEventListener = new EventListener();

        public CreatureCardManager(IKwdFile kwdFile, EntityData entityData, Element creaturePanel, CreaturePortraitScrollControl portraitScroll, WorkerAmountControl workerAmountControl, Screen hud, short playerId) {
            this.kwdFile = kwdFile;
            this.entityData = entityData;
            this.creaturePanel = creaturePanel;
            this.portraitScroll = portraitScroll;
            this.workerAmountControl = workerAmountControl;
            this.hud = hud;

            impId = kwdFile.getImp().getCreatureId();

            this.workerAmountControl.addListener(creatureCardEventListener);

            playerCreatureEntities = entityData.getEntities(new FieldFilter(Owner.class, "ownerId", playerId), CreatureComponent.class, Health.class, Owner.class);
            processAddedPlayerCreatureEntities(playerCreatureEntities);
        }

        public void update(float tpf) {

            // Get our creatures for monitoring
            if (playerCreatureEntities.applyChanges()) {
                processAddedPlayerCreatureEntities(playerCreatureEntities.getAddedEntities());
                processDeletedPlayerCreatureEntities(playerCreatureEntities.getRemovedEntities());
            }

            // Update the creatures individually
            Set<Entity> modifiedCreatures = new LinkedHashSet<>();
            for (WatchedEntity watchedEntity : creatureEntities.values()) {
                if (watchedEntity.applyChanges()) {
                    modifiedCreatures.add(watchedEntity);
                }
            }
            if (!modifiedCreatures.isEmpty()) {
                processChangedPlayerCreatureEntities(modifiedCreatures);
            }
        }

        /**
         * Get the number of imps the player has
         *
         * @return the imp count
         */
        public int getImpCount() {
            return impCount;
        }

        public void cleanup() {
            playerCreatureEntities.release();

            for (WatchedEntity watchedEntity : creatureEntities.values()) {
                watchedEntity.release();
            }
            creatureEntities.clear();
            workerAmountControl.removeListener(creatureCardEventListener);
        }

        private void processAddedPlayerCreatureEntities(Set<Entity> entities) {
            Set<Entity> added = new LinkedHashSet<>();
            for (Entity entity : entities) {
                WatchedEntity watchedEntity = entityData.watchEntity(entity.getId(), new Class[]{CreatureAi.class, CreatureComponent.class,
                    AttackTarget.class, TaskComponent.class, Position.class, CreatureImprisoned.class, CreatureMood.class});
                creatureEntities.put(entity.getId(), watchedEntity);
                added.add(watchedEntity);
            }

            // Count them right away, a creature that stands still does not change
            if (!added.isEmpty()) {
                processChangedPlayerCreatureEntities(added);
            }
        }

        private void processDeletedPlayerCreatureEntities(Set<Entity> entities) {
            Set<Short> deletedCreatures = new LinkedHashSet<>();
            for (Entity entity : entities) {

                // Remove from the list
                Short creatureId = creatureIdsByEntityIds.remove(entity.getId());
                if (creatureId != null) {
                    Set<EntityId> creatureSet = creaturesByTypes.get(creatureId);
                    if (creatureSet != null) {
                        creatureSet.remove(entity.getId());
                        deletedCreatures.add(creatureId);
                    }
                }
                creatureEntities.remove(entity.getId()).release();
            }

            updateCreatureCards(deletedCreatures);
        }

        private void updateCreatureCards(Set<Short> creatureTypes) {

            // Update the creature cards
            for (Short creatureId : creatureTypes) {

                // Imps
                if (creatureId == impId) {
                    updateWorkerStatistics();
                    continue;
                }

                int realTotal = creaturesByTypes.get(creatureId).size();
                CreatureCardControl card = creatureCardControls.get(creatureId);

                // Remove the card if no longer any creatures of the type
                if (realTotal == 0 && card != null) {
                    card.removeListener(creatureCardEventListener);
                    card.getElement().markForRemoval(); // Remove
                    creatureCardControls.remove(creatureId);
                } else if (realTotal > 0) {

                    // Create the card if it doesn't exist
                    if (card == null) {
                        card = createPlayerCreatureIcon(kwdFile.getCreature(creatureId), hud, creaturePanel);
                        creatureCardControls.put(creatureId, card);
                    }

                    updateCreatureCardCounts(card, creatureId);
                }
            }
            if (!creatureTypes.isEmpty()) {
                List<Element> portraits = new ArrayList<>(creatureCardControls.size());
                for (CreatureCardControl card : creatureCardControls.values()) {
                    portraits.add(card.getElement());
                }
                portraitScroll.setPortraits(portraits);
            }
        }

        private void processChangedPlayerCreatureEntities(Set<Entity> entities) {
            Set<Short> modifiedCreatures = new LinkedHashSet<>();
            for (Entity entity : entities) {
                short creatureId = CreaturePortraitResolver.cardTypeId(
                        kwdFile.getCreature(entity.get(CreatureComponent.class).creatureId));
                Short oldCreatureId = creatureIdsByEntityIds.put(entity.getId(), creatureId);
                if (oldCreatureId != null) {

                    // We have the creature already on our list, update it
                    modifiedCreatures.add(creatureId);
                    modifiedCreatures.add(oldCreatureId);

                    // See if it still qualifies
                    if (isValidEntity(entity)) {

                        // The creature has changed its type
                        if (creatureId != oldCreatureId) {
                            creaturesByTypes.get(oldCreatureId).remove(entity.getId());
                            Set<EntityId> creatureSet = creaturesByTypes.get(creatureId);
                            if (creatureSet == null) {
                                creatureSet = new LinkedHashSet<>();
                                creaturesByTypes.put(creatureId, creatureSet);
                            }
                            creatureSet.add(entity.getId());
                        }
                    } else {
                        creatureIdsByEntityIds.remove(entity.getId());
                        creaturesByTypes.get(oldCreatureId).remove(entity.getId());
                    }
                } else if (isValidEntity(entity)) {

                    // New
                    creatureIdsByEntityIds.put(entity.getId(), creatureId);
                    Set<EntityId> creatureSet = creaturesByTypes.get(creatureId);
                    if (creatureSet == null) {
                        creatureSet = new LinkedHashSet<>();
                        creaturesByTypes.put(creatureId, creatureSet);
                    }
                    creatureSet.add(entity.getId());
                    modifiedCreatures.add(creatureId);
                }
            }

            updateCreatureCards(modifiedCreatures);
        }

        /**
         * Checks if the entity qualifies to be added to a card. Even if it may
         * qualify, it might not be qualified to be added to the count
         *
         * @param entity entity to check
         * @return {@code true} if entity should be added on a card
         */
        private boolean isValidEntity(Entity entity) {
            return true;
        }

        private CreatureCardControl createPlayerCreatureIcon(Creature creature, Screen hud, Element parent) {
            ArtResource portrait = CreaturePortraitResolver.resolve(creature, kwdFile::getCreature);
            String portraitName = portrait != null ? portrait.getName() : "Logo";
            ControlBuilder cb = new ControlBuilder("creature") {
                {
                    filename(AssetUtils.getCanonicalAssetKey(AssetsConverter.TEXTURES_FOLDER
                            + File.separator + portraitName + ".png"));
                    parameter("creatureId", Integer.toString(creature.getCreatureId()));
                    parameter("creatureName", Utils.getMainTextResourceBundle().getString(
                            Integer.toString(creature.getNameStringId())));
                    id("creature_" + creature.getCreatureId());
                }
            };
            Element element = cb.build(parent);
            CreatureCardControl creatureCardControl = element.getControl(CreatureCardControl.class);

            // Add the event listener
            creatureCardControl.addListener(creatureCardEventListener);

            // New cards show the view that is currently selected
            creatureCardControl.setState(workerAmountControl.getState());

            return creatureCardControl;
        }

        private void updateCreatureCardCounts(CreatureCardControl card, short creatureId) {
            int unhappyThreshold = unhappyThreshold(creatureId);
            int[] counts = new int[CreatureUIState.values().length];
            int total = 0;
            for (EntityId entityId : creaturesByTypes.get(creatureId)) {
                Entity entity = creatureEntities.get(entityId);
                if (isIncludeEntityInCount(entity)) {
                    total++;
                    for (CreatureUIState uiState : CreatureUIState.values()) {
                        if (uiState.matches(entity, unhappyThreshold)) {
                            counts[uiState.ordinal()]++;
                        }
                    }
                }
            }
            card.setTotal(total);
            card.setIdle(counts[CreatureUIState.IDLE.ordinal()]);
            card.setBusy(counts[CreatureUIState.BUSY.ordinal()]);
            card.setWork(counts[CreatureUIState.WORK.ordinal()]);
            card.setFight(counts[CreatureUIState.FIGHT.ordinal()]);
            card.setDefence(counts[CreatureUIState.DEFENCE.ordinal()]);
            card.setHappy(counts[CreatureUIState.HAPPY.ordinal()]);
            card.setUnhappy(counts[CreatureUIState.UNHAPPY.ordinal()]);
            card.setAngry(counts[CreatureUIState.ANGRY.ordinal()]);
        }

        private int unhappyThreshold(short creatureId) {
            return CreatureMood.toRuntimeThreshold(kwdFile.getCreature(creatureId).getAttributes().getUnhappyThreshold());
        }

        /**
         * Checks if the entity adds to the count
         *
         * @param entity entity to check
         * @return {@code true} if entity should be added on a count
         */
        private boolean isIncludeEntityInCount(Entity entity) {
            return (entity.get(Position.class) != null);
        }

        private void updateWorkerStatistics() {

            // Calculate
            int impTotal = 0;
            int impIdle = 0;
            int impFighting = 0;
            int impBusy = 0;

            Set<EntityId> imps = creaturesByTypes.get(impId);
            for (EntityId entityId : imps) {
                Entity entity = creatureEntities.get(entityId);
                if (entity.get(Position.class) == null
                        || entity.get(Death.class) != null) {
                    continue;
                }

                AttackTarget attackTarget = entity.get(AttackTarget.class);
                CreatureAi creatureAi = entity.get(CreatureAi.class);
                if (creatureAi != null && creatureAi.getCreatureState() == CreatureState.IDLE) {
                    impIdle++;
                } else if (attackTarget != null) {
                    impFighting++;
                } else {
                    impBusy++;
                }
                impTotal++;
            }

            // All our living imps count for the Create Imp price, also the ones in hand
            impCount = 0;
            for (EntityId entityId : imps) {
                Entity entity = creatureEntities.get(entityId);
                if (entity != null && entity.get(Death.class) == null) {
                    impCount++;
                }
            }

            // Set the amounts
            workerAmountControl.setBusy(impBusy);
            workerAmountControl.setFight(impFighting);
            workerAmountControl.setIdle(impIdle);
            workerAmountControl.setTotal(impTotal);
        }

        private final class EventListener implements CreatureCardEventListener {

            private final Map<Short, Integer> selectionIndices = new HashMap<>();

            @Override
            public void zoomTo(short creatureId, CreatureUIState uiState) {
                Entity entity = getNextCreature(creatureId, uiState);
                if (entity != null) {
                    state.zoomToPosition(entity.get(Position.class).position, true);
                }
            }

            @Override
            public void pickUp(short creatureId, CreatureUIState uiState) {
                Entity entity = getNextCreature(creatureId, uiState);
                if (entity != null) {
                    pickUpEntity(entity.getId());
                }
            }

            /**
             * Get the next creature of the selected type. And advances the
             * current selection
             *
             * @param creatureId the type of creature
             * @param state the state filter
             * @return the next creature of the type
             */
            private Entity getNextCreature(short creatureId, CreatureUIState state) {
                List<EntityId> creatureList = new ArrayList<>(creaturesByTypes.get(creatureId));
                Integer index = selectionIndices.get(creatureId);
                if (index == null || index >= creatureList.size()) {
                    index = 0;
                }

                // Loop until filter hits or we looped it around
                int startIndex = index;
                Entity selectedCreature = null;
                do {
                    EntityId creature = creatureList.get(index);
                    Entity entity = creatureEntities.get(creature);
                    index++;
                    if (entity.get(Position.class) != null
                            && (state == null || state.matches(entity, unhappyThreshold(creatureId)))) {
                        selectionIndices.put(creatureId, index);
                        selectedCreature = entity;
                        break;
                    }

                    if (index == creatureList.size()) {
                        index = 0;
                    }
                } while (index != startIndex);
                return selectedCreature;
            }

        }

    }

    /**
     * The elements and items of the pause menu page being built
     */
    private static final class MenuPage {

        private final Label title;
        private final Element columnOne;
        private final Element columnTwo;
        private final Element navigationOne;
        private final Element navigationTwo;
        private final List<GameMenu> items = new ArrayList<>();

        private MenuPage(Label title, Element columnOne, Element columnTwo, Element navigationOne, Element navigationTwo) {
            this.title = title;
            this.columnOne = columnOne;
            this.columnTwo = columnTwo;
            this.navigationOne = navigationOne;
            this.navigationTwo = navigationTwo;
        }

        /**
         * Removes the content of the previously shown page
         */
        private void clear() {
            for (Element column : List.of(columnOne, columnTwo, navigationOne, navigationTwo)) {
                for (Element element : column.getChildren()) {
                    element.markForRemoval();
                }
            }
        }
    }

    private static final class GameMenu {

        private String title;
        private String action;
        private String id;
        private Element parent;

        public GameMenu() {
        }

        public GameMenu(String id, String title, String action, Element parent) {
            this.id = id;
            this.title = title;
            this.action = action;
            this.parent = parent;
        }
    }
}
