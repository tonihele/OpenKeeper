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
package toniarts.openkeeper.game.network;

import com.jme3.network.serializing.Serializer;
import com.jme3.network.serializing.SerializerRegistration;
import com.jme3.scene.Node;
import com.simsilica.es.ComponentFilter;
import com.simsilica.es.EntityComponent;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.base.DefaultEntityData;
import com.simsilica.es.net.EntitySerializers;
import com.simsilica.es.net.GetEntitySetMessage;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.WoodenBridgeDecay;
import toniarts.openkeeper.game.state.session.GameSession;
import toniarts.openkeeper.game.state.session.GameSessionListener;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.view.CameraTargetCycler;
import toniarts.openkeeper.view.PortalEffectState;
import toniarts.openkeeper.view.text.GuardPostCounter;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Checks the serializer registrations of {@link NetworkServer}
 */
class NetworkServerTest {

    @Test
    void testEveryComponentIsRegistered() throws Exception {
        // Touching the Serializer first initializes it before FieldSerializer,
        // the other way round its default registrations fail
        Serializer.getExactSerializerRegistration(EntityId.class);
        NetworkServer.initialize();
        String componentPackage = Position.class.getPackageName();
        Path classes = Paths.get(Position.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        assumeTrue(Files.isDirectory(classes), "Components are not in a folder");

        Set<String> registered = Serializer.getSerializerRegistrations().stream()
                .map(SerializerRegistration::getType).map(Class::getName).collect(Collectors.toSet());
        Set<String> missing = new TreeSet<>();
        try (Stream<Path> files = Files.list(classes.resolve(componentPackage.replace('.', '/')))) {
            for (Path classFile : files.toList()) {
                String fileName = classFile.getFileName().toString();
                if (!fileName.endsWith(".class") || fileName.contains("$")) {
                    continue;
                }
                Class<?> type = Class.forName(componentPackage + "." + fileName.substring(0, fileName.length() - 6));
                if (EntityComponent.class.isAssignableFrom(type) && !type.isInterface()
                        && !Modifier.isAbstract(type.getModifiers()) && !registered.contains(type.getName())) {
                    missing.add(type.getSimpleName());
                }
            }
        }

        assertTrue(missing.isEmpty(), "Components not registered in NetworkServer: " + missing);
    }

    @Test
    void stageOfABurningBridgeReachesTheGuests() throws Exception {
        Serializer.getExactSerializerRegistration(EntityId.class);
        NetworkServer.initialize();
        ByteBuffer buffer = ByteBuffer.allocate(1024);

        Serializer.writeClassAndObject(buffer, new WoodenBridgeDecay(WoodenBridgeDecay.BURNT_STAGE));
        buffer.flip();

        assertEquals(WoodenBridgeDecay.BURNT_STAGE, ((WoodenBridgeDecay) Serializer.readClassAndObject(buffer)).stage);
    }

    @Test
    void theEntityFiltersOfAGuestReachTheServer() {
        Serializer.getExactSerializerRegistration(EntityId.class);
        EntitySerializers.initialize();
        NetworkServer.initialize();
        List<GetEntitySetMessage> requests = new ArrayList<>();
        DefaultEntityData entityData = new DefaultEntityData() {
            @Override
            public EntitySet getEntities(ComponentFilter filter, Class... types) {
                requests.add(new GetEntitySetMessage(0, filter, types));
                return super.getEntities(filter, types);
            }
        };
        PortalEffectState portalEffects = new PortalEffectState(null, entityData, new Node(), null);
        portalEffects.initialize(null, null);
        portalEffects.cleanup();
        new GuardPostCounter(entityData, Player.KEEPER2_ID, trapId -> true);
        new CameraTargetCycler(entityData, Player.KEEPER2_ID);

        assertFalse(requests.isEmpty());
        for (GetEntitySetMessage request : requests) {
            assertDoesNotThrow(() -> Serializer.writeClassAndObject(ByteBuffer.allocate(1024), request), request.toString());
        }
    }

    @Test
    void testEveryEnumOfTheSessionCallsIsRegistered() {
        Serializer.getExactSerializerRegistration(EntityId.class);
        NetworkServer.initialize();
        Set<String> missing = new TreeSet<>();
        for (Class<?> calls : List.of(GameSession.class, GameSessionListener.class)) {
            for (Method method : calls.getMethods()) {
                for (Class<?> type : method.getParameterTypes()) {
                    if (type.isEnum() && Serializer.getExactSerializerRegistration(type) == null) {
                        missing.add(type.getName());
                    }
                }
            }
        }

        assertTrue(missing.isEmpty(), "Enums not registered in NetworkServer: " + missing);
    }
}
