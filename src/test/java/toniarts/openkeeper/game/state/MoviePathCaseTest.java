/*
 * Copyright (C) 2014-2026 OpenKeeper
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

import com.jme3.app.SimpleApplication;
import com.jme3.app.state.AppStateManager;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import sun.reflect.ReflectionFactory;
import toniarts.openkeeper.utils.PathUtils;
import toniarts.openkeeper.video.MovieState;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The movies of the game are found whatever the case of their file names is,
 * the installation has for example {@code CutSceneLevel1.tgq}
 */
class MoviePathCaseTest {

    private static final String MOVIE = "CutSceneLevel1";

    @TempDir
    Path dkFolder;

    private String previousDkFolder;
    private final AppStateManager stateManager = new AppStateManager(new SimpleApplication() {
        @Override
        public void simpleInitApp() {
        }
    });

    @BeforeEach
    void setUp() throws IOException {
        previousDkFolder = PathUtils.getDKIIFolder();
        PathUtils.setDKIIFolder(dkFolder.toString() + File.separator);
        Path movies = Files.createDirectories(dkFolder.resolve("Data").resolve("Movies"));
        Files.createFile(movies.resolve(MOVIE + ".tgq"));
    }

    @AfterEach
    void tearDown() {
        PathUtils.setDKIIFolder(previousDkFolder == null ? "" : previousDkFolder);
    }

    @Test
    void menuFindsItsMovie() throws Exception {
        MainMenuState menu = allocate(MainMenuState.class);
        set(menu, "stateManager", stateManager);

        menu.playMovie(MOVIE);

        assertNotNull(stateManager.getState(MovieState.class), "the movie plays");
    }

    @Test
    void cutsceneFindsItsMovie() throws Exception {
        CutsceneState cutscene = new CutsceneState(new MainMenuScreenController.Cutscene(1, "000", MOVIE, "", ""),
                () -> {
                });
        set(cutscene, "stateManager", stateManager);
        Method playMovie = CutsceneState.class.getDeclaredMethod("playMovie");
        playMovie.setAccessible(true);

        playMovie.invoke(cutscene);

        assertNotNull(stateManager.getState(MovieState.class), "the movie plays");
    }

    /**
     * An instance without running a constructor, the main menu loads the whole
     * front end in it
     */
    private static <T> T allocate(Class<T> type) throws Exception {
        Constructor<?> constructor = ReflectionFactory.getReflectionFactory()
                .newConstructorForSerialization(type, Object.class.getDeclaredConstructor());
        return type.cast(constructor.newInstance());
    }

    private static void set(Object target, String fieldName, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
