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
package toniarts.openkeeper.mcp;

import com.jme3.system.AppSettings;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import toniarts.openkeeper.utils.SettingUtils;

/**
 * {@link LevelConfig#resolve} writes the Dungeon Keeper II folder into the game's global settings. A test that
 * resolves a temporary folder would leave it there for the next test, which then falls back to this stale value
 * when no folder is configured. This puts the setting back as it was before each test, and also removes what
 * was in it from earlier runs of other tests, so that no test starts with a folder it did not configure itself.
 */
final class Dk2SettingGuard implements BeforeEachCallback, AfterEachCallback {

    private static final ExtensionContext.Namespace NAMESPACE = ExtensionContext.Namespace.create(Dk2SettingGuard.class);

    @Override
    public void beforeEach(ExtensionContext context) {
        AppSettings settings = SettingUtils.getInstance().getSettings();
        context.getStore(NAMESPACE).put("value", settings.get(LevelConfig.SETTINGS_KEY));
    }

    @Override
    public void afterEach(ExtensionContext context) {
        AppSettings settings = SettingUtils.getInstance().getSettings();
        Object value = context.getStore(NAMESPACE).get("value");
        if (value == null) {
            settings.remove(LevelConfig.SETTINGS_KEY);
        } else {
            settings.put(LevelConfig.SETTINGS_KEY, value);
        }
    }
}
