/* Copyright (C) 2026 OpenKeeper. SPDX-License-Identifier: GPL-3.0-or-later */
package toniarts.openkeeper.game.network;

import com.jme3.math.Vector3f;
import com.jme3.network.serializing.Serializer;
import com.simsilica.es.EntityComponent;
import com.simsilica.es.EntityId;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import toniarts.openkeeper.game.component.CreatureMeleeAttack;
import toniarts.openkeeper.game.component.CreatureSpell;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Every component goes over the network: the client creates it empty and the
 * serializer fills in its fields. This sends each one with values in its
 * plain fields through the registry that NetworkServer sets up and checks
 * that the same values come out.
 */
class ComponentNetworkRoundTripTest {

    @BeforeAll
    static void registerTheNetworkClasses() {
        // Touch the Serializer first, see NetworkServerTest
        Serializer.getExactSerializerRegistration(EntityId.class);
        NetworkServer.initialize();
    }

    static Stream<Class<?>> components() throws Exception {
        String componentPackage = Position.class.getPackageName();
        Path classes = Paths.get(Position.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        assumeTrue(Files.isDirectory(classes), "Components are not in a folder");
        List<Class<?>> types = new ArrayList<>();
        try (Stream<Path> files = Files.list(classes.resolve(componentPackage.replace('.', '/')))) {
            for (Path classFile : files.sorted().toList()) {
                String fileName = classFile.getFileName().toString();
                if (!fileName.endsWith(".class") || fileName.contains("$")) {
                    continue;
                }
                Class<?> type = Class.forName(componentPackage + "." + fileName.substring(0, fileName.length() - 6));
                if (EntityComponent.class.isAssignableFrom(type) && !type.isInterface() && !type.isEnum()
                        && !Modifier.isAbstract(type.getModifiers())) {
                    types.add(type);
                }
            }
        }
        return types.stream();
    }

    @ParameterizedTest
    @MethodSource("components")
    void survivesTheTripOverTheNetwork(Class<?> type) throws Exception {
        Object sent = type.getConstructor().newInstance();
        int index = 1;
        for (Field field : fields(type)) {
            Object value = sample(field.getType(), index++);
            if (value != null) {
                field.set(sent, value);
            }
        }

        ByteBuffer buffer = ByteBuffer.allocate(64 * 1024);
        Serializer.writeClassAndObject(buffer, sent);
        buffer.flip();
        Object received = Serializer.readClassAndObject(buffer);

        assertSame(type, received.getClass());
        assertFalse(buffer.hasRemaining(), "everything written is read back");
        for (Field field : fields(type)) {
            assertTrue(Objects.deepEquals(field.get(sent), field.get(received)),
                    type.getSimpleName() + "." + field.getName() + " comes back the same");
        }
    }

    @Test
    void aMissingAttackGoesOverTheNetworkAsNull() throws Exception {
        Serializer serializer = Serializer.getSerializer(CreatureMeleeAttack.class);

        ByteBuffer buffer = ByteBuffer.allocate(64);
        serializer.writeObject(buffer, null);
        buffer.flip();

        assertNull(serializer.readObject(buffer, CreatureMeleeAttack.class));
        assertFalse(buffer.hasRemaining());
    }

    private static List<Field> fields(Class<?> type) {
        // The fields of an abstract parent (e.g. Attack) go over the network as well
        List<Field> fields = new ArrayList<>();
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                int modifiers = field.getModifiers();
                if (Modifier.isStatic(modifiers) || Modifier.isTransient(modifiers)) {
                    continue;
                }
                field.setAccessible(true);
                fields.add(field);
            }
        }
        return fields;
    }

    /**
     * A value that differs from the default of the field, for the types every
     * component may carry. Other types keep what the constructor gave them
     */
    private static Object sample(Class<?> type, int index) {
        if (type == int.class || type == Integer.class) {
            return 1000 + index;
        } else if (type == short.class || type == Short.class) {
            return (short) (100 + index);
        } else if (type == byte.class || type == Byte.class) {
            return (byte) index;
        } else if (type == long.class || type == Long.class) {
            return 100_000L + index;
        } else if (type == float.class || type == Float.class) {
            return index + 0.25f;
        } else if (type == double.class || type == Double.class) {
            return index + 0.5;
        } else if (type == boolean.class || type == Boolean.class) {
            return true;
        } else if (type == String.class) {
            return "value " + index;
        } else if (type == Point.class) {
            return new Point(index, index + 1);
        } else if (type == Vector3f.class) {
            return new Vector3f(index, 0.5f, index + 1);
        } else if (type == EntityId.class) {
            return new EntityId(index);
        } else if (type.isEnum() && type.getEnumConstants().length > 0) {
            Object[] constants = type.getEnumConstants();
            return constants[index % constants.length];
        }
        return null;
    }
}
