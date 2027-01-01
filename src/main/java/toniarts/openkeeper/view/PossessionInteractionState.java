/*
 * Copyright (C) 2014-2015 OpenKeeper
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
package toniarts.openkeeper.view;

import com.jme3.app.Application;
import com.jme3.app.state.AppStateManager;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.RawInputListener;
import com.jme3.input.event.JoyAxisEvent;
import com.jme3.input.event.JoyButtonEvent;
import com.jme3.input.event.KeyInputEvent;
import com.jme3.input.event.MouseButtonEvent;
import com.jme3.input.event.MouseMotionEvent;
import com.jme3.input.event.TouchEvent;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.EntityId;
import java.lang.System.Logger;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.game.console.ConsoleState;
import toniarts.openkeeper.game.data.Settings;
import toniarts.openkeeper.game.state.AbstractPauseAwareState;
import toniarts.openkeeper.game.state.GameClientState;
import toniarts.openkeeper.game.state.PlayerState;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.view.PossessionCameraControl.Direction;

/**
 * State for managing player interactions in the world while possessing a
 * creature
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 * @author ArchDemon
 */
// TODO: States, now only selection
public abstract class PossessionInteractionState extends AbstractPauseAwareState {

    public enum Action {

        MELEE, SPELL_1, SPELL_2, SPELL_3, ABILITY_1, ABILITY_2, GROUP
    }

    private static final Logger logger = System.getLogger(PossessionInteractionState.class.getName());
    
    private Main app;

    private AppStateManager stateManager;
    private InputManager inputManager;

    private EntityId target;
    /**
     * Carries the camera in and out of the creature. Not the creature's model,
     * that one goes at once if the creature dies without leaving a body
     */
    private final Node cameraTransitionNode = new Node("Possession camera transition");
    private RawInputListener inputListener;
    public Vector2f mousePosition = Vector2f.ZERO;
    private Action action;
    private boolean controlDown;

    public PossessionInteractionState(boolean enabled) {
        super.setEnabled(enabled);
    }

    @Override
    public void initialize(final AppStateManager stateManager, final Application app) {
        super.initialize(stateManager, app);
        this.app = (Main) app;
        this.stateManager = this.app.getStateManager();
        inputManager = this.app.getInputManager();

        initializeInput();

        // Add listener
        if (isEnabled()) {
            setEnabled(true);
        }
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);

        if (!isInitialized()) {
            return;
        }

        cancelCameraTransition();
        inputManager.setCursorVisible(!enabled);
        controlDown = false;

        if (enabled) {
            changeAction(Action.MELEE);
            app.getInputManager().addRawInputListener(inputListener);

            // Remember the zoom to come back to when leaving the possession
            stateManager.getState(PlayerCameraState.class).getCamera().saveZoom();

            // Fly into the creature, then hand over to the first person camera
            Spatial spatial = getTargetSpatial();
            if (spatial == null) {
                stateManager.getState(PossessionCameraState.class).setEnabled(true);
                onEnter();
            } else {
                // To its eyes, the first person view starts there
                Creature creature = stateManager.getState(PossessionCameraState.class).getCreature();
                Vector3f eyes = spatial.getWorldTranslation().add(0, creature != null ? creature.getAttributes().getEyeHeight() : 0, 0);
                startCameraTransition(eyes, spatial.getWorldRotation(), new PossessionCameraControl(app.getCamera(), Direction.ENTRANCE) {
                    @Override
                    public void onExit() {
                        cancelCameraTransition();
                        if (PossessionInteractionState.this.isEnabled()) {
                            stateManager.getState(PossessionCameraState.class).setEnabled(true);
                            PossessionInteractionState.this.onEnter();
                        }
                    }
                });
            }
        } else {
            Spatial spatial = getTargetSpatial();
            stateManager.getState(PossessionCameraState.class).setEnabled(false);
            app.getInputManager().removeRawInputListener(inputListener);

            // Show the normal HUD as soon as the exit transition begins, rather
            // than waiting for the camera to finish flying out
            onExitStart();

            // Fly out of the creature back to the keeper view above it, from where the player looks now
            Vector3f location = app.getCamera().getLocation().clone();
            Quaternion rotation = app.getCamera().getRotation().clone();
            PlayerCamera pc = stateManager.getState(PlayerCameraState.class).getCamera();
            pc.initialize();
            if (spatial == null) {
                onExit();
            } else {
                pc.setLookAt(spatial.getWorldTranslation());
                startCameraTransition(location, rotation, new PossessionCameraControl(app.getCamera(), Direction.EXIT) {
                    @Override
                    public void onExit() {
                        cancelCameraTransition();
                        PossessionInteractionState.this.onExit();
                    }
                });
            }
            target = null;
        }
    }

    private void startCameraTransition(Vector3f location, Quaternion rotation, PossessionCameraControl control) {
        cameraTransitionNode.setLocalTranslation(location);
        cameraTransitionNode.setLocalRotation(rotation);
        app.getRootNode().attachChild(cameraTransitionNode);
        cameraTransitionNode.addControl(control);
    }

    private void cancelCameraTransition() {
        cameraTransitionNode.removeControl(PossessionCameraControl.class);
        cameraTransitionNode.removeFromParent();
    }

    /**
     * The model of the possessed creature, if it is still in the scene
     */
    private Spatial getTargetSpatial() {
        if (target == null) {
            return null;
        }
        PlayerEntityViewState entityViewState = stateManager.getState(GameClientState.class).getEntityViewState();
        Spatial spatial = entityViewState != null ? entityViewState.getEntitySpatial(target) : null;
        return spatial != null && spatial.getParent() != null ? spatial : null;
    }

    @Override
    public void cleanup() {
        cancelCameraTransition();
        app.getInputManager().removeRawInputListener(inputListener);

        super.cleanup();
    }

    @Override
    public boolean isPauseable() {
        return false;
    }

    /**
     * Gives the mouse and the keys to the pause menu and back. The possession
     * itself goes on.
     *
     * @param paused true when the game is paused
     */
    public void setPaused(boolean paused) {
        inputManager.setCursorVisible(paused);
        if (paused) {
            useAttack(false);
            inputManager.removeRawInputListener(inputListener);
        } else {
            inputManager.addRawInputListener(inputListener);
        }
        stateManager.getState(PossessionCameraState.class).setPaused(paused);
    }

    /**
     * Get the current interaction state item id
     *
     * @return current interaction state item id
     */
    public Action getAction() {
        return action;
    }

    private void changeAction(Action action) {
        if (this.action != action) {
            this.action = action;
            onActionChange(action);
        }
    }

    /**
     * The Bile Demon's and the Vampire's hypnotism are used like a spell, their
     * key selects them and the attack uses them (0x40FDA0, 0x4100F0). The
     * other abilities are used as their key goes down.
     *
     * @param ability 1 or 2, the creature's first or second ability
     * @return whether the ability is used with the attack
     */
    private boolean isUsedWithAttack(int ability) {
        Creature creature = stateManager.getState(PossessionCameraState.class).getCreature();
        if (creature == null) {
            return false;
        }
        Creature.SpecialAbility specialAbility = ability == 1 ? creature.getFirstPersonSpecialAbility1() : creature.getFirstPersonSpecialAbility2();
        return specialAbility == Creature.SpecialAbility.PICK_UP_WORKERS || specialAbility == Creature.SpecialAbility.HYPNOTISE;
    }

    public EntityId getTarget() {
        return target;
    }

    public void setTarget(EntityId target) {
        this.target = target;
        stateManager.getState(PossessionCameraState.class).setTarget(target);
    }

    /**
     * The attack key, the left mouse button or the configured use/attack key
     * (Space), does the melee attack. In the original both go to the same
     * function (0x4100F0).
     *
     * @param pressed whether the key went down or up
     */
    private void useAttack(boolean pressed) {
        // The melee attack, the spells and the group, but always let go of the attack
        int spell = switch (action) {
            case SPELL_1 -> 1;
            case SPELL_2 -> 2;
            case SPELL_3 -> 3;
            default -> 0;
        };
        if (action == Action.GROUP && pressed) {
            stateManager.getState(GameClientState.class).getGameClientService().addPossessedFollower();
        } else if (action == Action.MELEE || spell > 0 || !pressed) {
            stateManager.getState(GameClientState.class).getGameClientService().setPossessedAttack(pressed, spell);
        }

        // Or the selected ability
        int ability = switch (action) {
            case ABILITY_1 -> 1;
            case ABILITY_2 -> 2;
            default -> 0;
        };
        if (ability > 0 && pressed && isUsedWithAttack(ability)) {
            stateManager.getState(GameClientState.class).getGameClientService().usePossessedAbility(ability);
        }
    }

    /**
     * Checks whether a key event is a key of the controls going down. Like in
     * DK II (0x4097E0), Ctrl must be held if and only if the key has it. Not
     * in the menu or while typing in the console.
     */
    private boolean isKeyPressed(KeyInputEvent evt, Settings.Setting setting) {
        ConsoleState console = stateManager.getState(ConsoleState.class);
        PlayerState playerState = stateManager.getState(PlayerState.class);
        return evt.isPressed() && !evt.isRepeating()
                && evt.getKeyCode() == Main.getUserSettings().getInteger(setting)
                && controlDown == Integer.valueOf(KeyInput.KEY_LCONTROL).equals(setting.getSpecialKey())
                && (console == null || !console.isEnabled())
                && (playerState == null || !playerState.isPaused());
    }

    private void initializeInput() {
        inputListener = new RawInputListener() {
            @Override
            public void beginInput() {
            }

            @Override
            public void endInput() {
            }

            @Override
            public void onJoyAxisEvent(JoyAxisEvent evt) {
            }

            @Override
            public void onJoyButtonEvent(JoyButtonEvent evt) {
            }

            @Override
            public void onMouseMotionEvent(MouseMotionEvent evt) {

                mousePosition.set(evt.getX(), evt.getY());
            }

            @Override
            public void onMouseButtonEvent(MouseButtonEvent evt) {
                if (evt.getButtonIndex() == MouseInput.BUTTON_LEFT) {
                    useAttack(evt.isPressed());
                } else if (evt.getButtonIndex() == MouseInput.BUTTON_RIGHT && evt.isReleased()) {

                    // The server tells us when the possession has ended
                    stateManager.getState(GameClientState.class).getGameClientService().endPossession();
                }
            }

            @Override
            public void onKeyEvent(KeyInputEvent evt) {
                if (evt.getKeyCode() == KeyInput.KEY_LCONTROL || evt.getKeyCode() == KeyInput.KEY_RCONTROL) {
                    controlDown = evt.isPressed();
                }

                // The whole group stops following the creature
                if (isKeyPressed(evt, Settings.Setting.POSSESSED_REMOVE_FROM_GROUP)) {
                    stateManager.getState(GameClientState.class).getGameClientService().dismissPossessedGroup();
                }

                // Same as the left mouse button, holding the key is not repeated here
                if (evt.getKeyCode() == (int) Settings.Setting.USE_ATTACK.getDefaultValue() && !evt.isRepeating()) {
                    useAttack(evt.isPressed());
                }

                // The creature uses its ability as the key goes down, the server knows what it does
                if (evt.isPressed() && !evt.isRepeating()) {
                    if (evt.getKeyCode() == (int) Settings.Setting.POSSESSED_SELECT_ABILITY_1.getDefaultValue() && !isUsedWithAttack(1)) {
                        stateManager.getState(GameClientState.class).getGameClientService().usePossessedAbility(1);
                    } else if (evt.getKeyCode() == (int) Settings.Setting.POSSESSED_SELECT_ABILITY_2.getDefaultValue() && !isUsedWithAttack(2)) {
                        stateManager.getState(GameClientState.class).getGameClientService().usePossessedAbility(2);
                    }
                }

                if (evt.getKeyCode() == (int) Settings.Setting.POSSESSED_SELECT_MELEE.getDefaultValue() && evt.isReleased()) {
                    changeAction(Action.MELEE);
                } else if (evt.getKeyCode() == (int) Settings.Setting.POSSESSED_SELECT_SPELL_1.getDefaultValue() && evt.isReleased()) {
                    changeAction(Action.SPELL_1);
                } else if (evt.getKeyCode() == (int) Settings.Setting.POSSESSED_SELECT_SPELL_2.getDefaultValue() && evt.isReleased()) {
                    changeAction(Action.SPELL_2);
                } else if (evt.getKeyCode() == (int) Settings.Setting.POSSESSED_SELECT_SPELL_3.getDefaultValue() && evt.isReleased()) {
                    changeAction(Action.SPELL_3);
                } else if (evt.getKeyCode() == (int) Settings.Setting.POSSESSED_SELECT_ABILITY_1.getDefaultValue() && evt.isReleased()) {
                    changeAction(Action.ABILITY_1);
                } else if (evt.getKeyCode() == (int) Settings.Setting.POSSESSED_SELECT_ABILITY_2.getDefaultValue() && evt.isReleased()) {
                    changeAction(Action.ABILITY_2);
                } else if (evt.getKeyCode() == (int) Settings.Setting.POSSESSED_SELECT_GROUP.getDefaultValue() && evt.isReleased()) {
                    changeAction(Action.GROUP);
                }
            }

            @Override
            public void onTouchEvent(TouchEvent evt) {
            }
        };
    }

    /**
     * A callback fired once the entrance transition (flying the camera into
     * the possessed creature) has finished and the first person camera has
     * taken over
     */
    protected abstract void onEnter();

    /**
     * A callback fired right when the exit transition (flying the camera back
     * out of the possessed creature) begins
     */
    protected abstract void onExitStart();

    /**
     * A callback for changing the interaction state
     *
     */
    protected abstract void onExit();

    protected abstract void onActionChange(Action action);
}
