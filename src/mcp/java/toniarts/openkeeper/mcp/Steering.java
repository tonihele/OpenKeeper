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

import com.simsilica.es.EntityId;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The creatures of one game that the MCP has possessed, or had possessed. It belongs to the game
 * ({@link WorldSource#steering}), not to a connection: a client that connects again finds them. Read and changed
 * inside {@link WorldSource#read} or on the thread of the game logic
 */
public final class Steering {

    final Map<EntityId, Possession> creatures = new LinkedHashMap<>();
}
