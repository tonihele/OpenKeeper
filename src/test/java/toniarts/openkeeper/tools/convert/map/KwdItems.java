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
package toniarts.openkeeper.tools.convert.map;

/**
 * Item layouts of the KWD catalogs, written in the order the parser reads
 * them. Values that tests assert on are parameters, the rest is zero.
 */
final class KwdItems {

    /**
     * The record size of the older files, the parser reads only the fields below and skips the rest
     */
    static final int CREATURE_BASE_SIZE = 5536;
    static final int CREATURE_FIELDS_SIZE = 5449;

    private KwdItems() {
    }

    static byte[] terrain(String name, int terrainId, long flags, int gold, KwdBytes completeArt) {
        KwdBytes w = new KwdBytes().str(name, 32);
        w.bytes(completeArt.toBytes()).noArt().noArt().noArt();
        w.light(1, 2, 3, 4, 0, 10, 20, 30, 40);
        w.fixed(1.5f).fixed(2.5f).i32((int) flags);
        w.u16(11).u16(12).u16(13).u16(gold).u16(15).u16(16).u16(17).u16(18).u16(19).u16(20).u16(21).u16(22).u16(23);
        for (int i = 0; i < 16; i++) {
            w.u16(100 + i);
        }
        w.u8(1).u8(2).u8(3).u8(4).u8(5).u8(6).u8(7).u8(8);
        w.u8(terrainId).u16(900).u8(31).u8(32);
        w.u8(50).u8(60).u8(70).u8(4);
        w.str("Dirt", 32).u16(1000).u8(80).u8(90).u8(100);
        w.str("DirtFp", 32).i32(77);
        return w.toBytes();
    }

    static byte[] door(String name, int doorId, long flags, int health) {
        KwdBytes w = new KwdBytes().str(name, 32);
        for (int i = 0; i < 6; i++) {
            w.noArt();
        }
        w.fixed(2f).u16(3).u16(4).i32(5).u16(6).u8(2).u8(9).i32((int) flags).u16(health).u16(120);
        w.u8(1).u8(2).u16(7).i32(8).u16(9).u16(10).u16(11).u16(12).u16(13).u16(14);
        w.u8(doorId).u8(15).u8(16).u8(17).str("DoorSound", 32);
        return w.toBytes();
    }

    static byte[] trap(String name, int trapId, long flags, int health, int triggerType) {
        KwdBytes w = new KwdBytes().str(name, 32);
        for (int i = 0; i < 5; i++) {
            w.noArt();
        }
        w.fixed(1f).fixed(2f).fixed(3f).fixed(4f).i32(5).fixed(6f).i32(7).i32(8).i32(9);
        w.u16(10).u16(11).i32((int) flags).u16(health).u16(13).u16(14).u16(15).u16(16).u16(17).u16(18).u16(19).u16(20).u16(21);
        w.u8(1).u8(2).u16(22).u16(23).u8(3).u8(triggerType).u8(trapId).u8(25).u8(26);
        w.str("TrapSound", 32).u8(2).u8(27).fixed(1f).fixed(2f).fixed(3f).fixed(0.5f).u16(28);
        return w.toBytes();
    }

    static byte[] room(String name, int roomId, int terrainId, long flags, int cost, KwdBytes torchArt) {
        KwdBytes w = new KwdBytes().str(name, 32);
        for (int i = 0; i < 10; i++) {
            w.noArt();
        }
        w.fixed(3f).u16(1).u16(2).i32((int) flags).u16(3).u16(4).u16(cost).u16(6).u16(7).u16(8).shortFixed(1.5f);
        for (int i = 0; i < 8; i++) {
            w.u16(200 + i);
        }
        w.u8(roomId).u8(50).u8(terrainId).u8(1).u8(9).u8(255).u8(128).u8(0);
        for (int i = 0; i < 8; i++) {
            w.u8(10 + i);
        }
        w.str("RoomSound", 32).u8(3).fixed(5f).bytes(torchArt.toBytes()).u8(5).u8(6).u16(-2);
        return w.toBytes();
    }

    static byte[] object(String name, int objectId, long flags) {
        KwdBytes w = new KwdBytes().str(name, 32);
        for (int i = 0; i < 9; i++) {
            w.noArt();
        }
        w.light(0, 0, 0, 1, 0, 1, 2, 3, 4);
        w.fixed(1f).fixed(2f).fixed(3f).fixed(4f).dbl(0.5f).u8(2).u8(1).u8(2).u8(3).i32((int) flags);
        w.u16(10).u16(11).u16(12).u16(13).u16(14).u16(15).u16(16).u16(17).u16(18);
        w.u8(objectId).u8(1).u8(4).u8(5).str("ObjSound", 32);
        return w.toBytes();
    }

    static byte[] creatureSpell(String name, int spellId, long flags) {
        KwdBytes w = new KwdBytes().str(name, 32).noArt().noArt();
        w.i32(1).i32(2).fixed(8f).i32((int) flags).u16(3).u16(4).u16(5).u16(6).u16(7).u16(8).u16(9);
        w.u8(spellId).u8(2).u8(3).u8(4).fixed(2f).u8(1).zeros(27);
        return w.toBytes();
    }

    static byte[] effectElement(String name, int id, long flags) {
        KwdBytes w = new KwdBytes().str(name, 32).noArt();
        w.fixed(1f).dbl(0.25f).dbl(0.5f).fixed(1f).fixed(2f).fixed(3f).fixed(4f).fixed(5f).fixed(6f).fixed(7f);
        w.i32((int) flags).u16(id).u16(1).u16(2).u16(3).u16(4).u16(5).u16(6).u8(7).u8(8).u8(9).u8(10).u8(11).u8(12).u16(13);
        return w.toBytes();
    }

    static byte[] effect(String name, int id, long flags, int[] generate, int genType) {
        KwdBytes w = new KwdBytes().str(name, 32).noArt().light(0, 0, 0, 1, 0, 1, 2, 3, 4);
        w.fixed(1f).dbl(0.25f).dbl(0.5f).fixed(2f).fixed(3f).fixed(4f).fixed(5f).fixed(6f).fixed(7f).fixed(8f);
        w.i32((int) flags).u16(id).u16(1).u16(2).u16(3).u16(4).u16(5).u16(6).u16(7).u16(8);
        for (int i = 0; i < 8; i++) {
            w.u16(i < generate.length ? generate[i] : 0);
        }
        w.u16(1).u16(-5).u16(5).u16(2).u16(3).u16(4).u16(5).u16(6).u16(7).u16(8).u16(9).u16(10);
        w.u8(genType).u8(3).u16(11);
        return w.toBytes();
    }

    static byte[] keeperSpell(String name, int id, long flags, int targetRule) {
        KwdBytes w = new KwdBytes().str(name, 32).noArt().noArt();
        w.i32(1).fixed(2f).i32(3).i32(4).u16(5).u8(targetRule).u8(6).i32((int) flags).u16(7).u16(8);
        w.u16(9).u16(10).u16(11).u16(12).u16(13);
        w.u8(id).u8(1).u8(2).str("SpellSound", 32).u16(14).u8(3).i32(15).i32(16).i32(17).noArt();
        w.str("GuiSound", 32).u8(1).u8(2);
        return w.toBytes();
    }

    static byte[] shot(String name, int shotId, long flags, int damageType) {
        KwdBytes w = new KwdBytes().str(name, 32).noArt().light(0, 0, 0, 1, 0, 1, 2, 3, 4);
        w.dbl(0.5f).fixed(1f).fixed(2f).i32(3).i32(4).i32(5).fixed(6f).i32((int) flags);
        for (int i = 1; i <= 8; i++) {
            w.u16(i);
        }
        w.u16(9).u8(shotId).u8(1).u8(2).u8(3).u8(4).u8(5).u8(6).u8(damageType).u8(1).u8(1).u8(1);
        w.str("ShotSound", 32).u16(10).fixed(11f);
        return w.toBytes();
    }

    /**
     * The AI section of a player, widths in the order read by the parser
     */
    private static final int[] AI_WIDTHS = widths("1*8 4*3 1*7 1*15 1*2 2 4*2 1*4 4*6 1*6 2*2 1*2 4 1*4 2 4*4 1*4 4 1*4 1*2 2 1*2 4 1*4 2*4 1*4");

    private static int[] widths(String spec) {
        java.util.List<Integer> list = new java.util.ArrayList<>();
        for (String part : spec.split(" ")) {
            String[] p = part.split("\\*");
            int count = p.length > 1 ? Integer.parseInt(p[1]) : 1;
            for (int i = 0; i < count; i++) {
                list.add(Integer.parseInt(p[0]));
            }
        }
        return list.stream().mapToInt(Integer::intValue).toArray();
    }

    static int aiSize() {
        int s = 0;
        for (int width : AI_WIDTHS) {
            s += width;
        }
        return s;
    }

    static byte[] player(String name, int playerId, int startingGold, boolean ai, int aiType, int aiSpeed) {
        KwdBytes w = new KwdBytes().i32(startingGold).i32(ai ? 1 : 0);
        for (int i = 0; i < AI_WIDTHS.length; i++) {
            int v = i == 0 ? aiType : i == 1 ? aiSpeed : 0;
            switch (AI_WIDTHS[i]) {
                case 1 ->
                    w.u8(v);
                case 2 ->
                    w.u16(v);
                default ->
                    w.i32(v);
            }
        }
        w.u16(66).u8(playerId).u16(1200).u16(3400).str(name, 32);
        return w.toBytes();
    }

    /**
     * Creature, without the extra bytes the newer files have
     */
    /** The attacks, the jobs and the hated jobs of a creature */
    private static void creatureAttacksAndJobs(KwdBytes w) {
        w.fixed(1f).fixed(2f);
        for (int i = 0; i < 3; i++) {
            w.fixed(1f).fixed(2f).fixed(3f).u8(1).u8(i == 0 ? 1 : 0).u8(3).u8(4).fixed(1f).u8(5).u8(6).u8(i == 2 ? 0 : 20 + i).u8(i + 1);
        }
        for (int i = 0; i < 4; i++) {
            w.u8(1).u8(10 + i);
        }
        for (int i = 0; i < 8; i++) {
            w.i32(1).u16(5).u16(6).u8(7).u8(8).u8(9).u8(10);
        }
        w.i32(1).i32(2);
        for (int i = 0; i < 3; i++) {
            w.i32(1).u16(5).u16(6);
        }
    }

    static byte[] creatureFields(String name, int creatureId, long flags, int attraction1, int attraction2, KwdBytes walkArt) {
        KwdBytes w = new KwdBytes().str(name, 32).zeros(84);
        w.bytes(walkArt.toBytes());
        for (int i = 0; i < 37; i++) {
            w.noArt();
        }
        w.u16(1).i32(2).i32(3).u8(4).u16(5).fixed(1.5f).u16(6).u16(7).fixed(8f);
        for (int i = 0; i < 9; i++) {
            w.u16(300 + i);
        }
        w.str("Translation", 32).fixed(2f).u8(9).u8(1).u8(11).u8(12).u8(13);
        w.noArt().light(1, 1, 1, 2, 0, 1, 2, 3, 4);
        // Attractions: type, first, second
        w.i32(attraction1).u16(7).u16(9);
        w.i32(attraction2).u16(0x12).u16(0x01);
        creatureAttacksAndJobs(w);
        w.fixed(1f).fixed(2f).fixed(3f);
        w.fixed(0.5f).fixed(0.75f).fixed(1f).i32(1).fixed(1.2f).fixed(2f).fixed(3f).fixed(4f).i32(60).i32(120);
        w.fixed(1f).fixed(2f).fixed(3f).fixed(4f).fixed(5f).fixed(6f).i32(1).i32(2).u16(25).u16(2);
        w.fixed(1.5f).i32(3).fixed(9f).fixed(10f).i32((int) flags).u16(1000).u8(1).u8(1);
        for (int i = 0; i < 12; i++) {
            w.u16(i == 4 ? 777 : i + 1);
        }
        w.u16(11).u16(12).shortFixed(1f).u16(13).u16(14).u16(15);
        for (int i = 0; i < 7; i++) {
            w.u16(i);
        }
        for (int i = 0; i < 6; i++) {
            w.u16(i);
        }
        w.u8(0).u8(0).u8(0).u8(0).u8(0).u8(0).u8(1).u8(2).u8(3);
        w.u8(creatureId).u8(4).u8(5).u8(6).u8(7).u8(1).u8(8).u8(9).u8(10).u8(1).u8(0).str("CreatureSound", 32).u8(1);
        w.noArt().u16(1).fixed(2f).noArt().u8(0).u8(0).noArt().i32(1).u16(2).u16(3);
        for (int i = 0; i < 6; i++) {
            w.noArt();
        }
        for (int i = 0; i < 7; i++) {
            w.fixed(1f).fixed(2f).fixed(3f);
        }
        w.noArt();
        for (int i = 0; i < 48; i++) {
            w.u16(i).u16(i + 100);
        }
        w.noArt().noArt().noArt().u16(4).i32(1).i32(2).i32(3).i32(4).noArt().i32(0);
        return w.toBytes();
    }

    static byte[] creature(String name, int creatureId, long flags, int attraction1, int attraction2, KwdBytes walkArt) {
        byte[] fields = creatureFields(name, creatureId, flags, attraction1, attraction2, walkArt);
        return java.util.Arrays.copyOf(fields, CREATURE_BASE_SIZE);
    }

    /**
     * The record of the newer files: the extra values come after the common fields and the record is bigger
     */
    static byte[] creatureExtra(String name, int creatureId, long flags, int flags2) {
        KwdBytes w = new KwdBytes().bytes(creatureFields(name, creatureId, flags, 0, 0, new KwdBytes().noArt()));
        for (int i = 0; i < 80; i++) {
            w.u8(i);
        }
        w.i32(flags2).u16(7).shortFixed(0.5f);
        return java.util.Arrays.copyOf(w.toBytes(), CREATURE_BASE_SIZE + 64);
    }

    // ---- Things: (tag, size) followed by the data

    static byte[] thing(int tag, byte[] data) {
        return new KwdBytes().i32(tag).i32(data.length).bytes(data).toBytes();
    }

    static byte[] thingObject(int x, int y, int objectId, int playerId, int money, int spellId) {
        return thing(194, new KwdBytes().i32(x).i32(y).u8(1).u8(2).u8(3).u8(4).i32(spellId).i32(money).u16(55)
                .u8(objectId).u8(playerId).toBytes());
    }

    static byte[] thingTrap(int x, int y, int trapId, int playerId, int shots) {
        return thing(195, new KwdBytes().i32(x).i32(y).i32(0).u8(shots).u8(trapId).u8(playerId).u8(0).toBytes());
    }

    static byte[] thingDoor(int x, int y, int doorId, int playerId, int flag) {
        return thing(196, new KwdBytes().i32(x).i32(y).i32(0).u16(77).u8(doorId).u8(playerId).u8(flag).u8(1).u8(2).u8(3).toBytes());
    }

    static byte[] thingActionPoint(int sx, int sy, int ex, int ey, int id, int next, String name, int flags) {
        return thing(197, new KwdBytes().i32(sx).i32(sy).i32(ex).i32(ey).u16(30).u16(flags).u16(5).u8(id).u8(next).str(name, 32).toBytes());
    }

    static byte[] thingNeutral(int x, int y, int z, int creatureId, int level, int flags) {
        return thing(198, new KwdBytes().i32(x).i32(y).i32(z).u16(500).u8(level).u8(flags).i32(1000).u16(9).u8(creatureId).u8(0).toBytes());
    }

    static byte[] thingGood(int x, int y, int z, int creatureId, int level, int objective, int apId) {
        return thing(199, goodData(x, y, z, creatureId, level, objective, apId));
    }

    private static byte[] goodData(int x, int y, int z, int creatureId, int level, int objective, int apId) {
        return new KwdBytes().i32(x).i32(y).i32(z).u16(600).u8(level).u8(1).i32(apId).i32(2000).u16(8).u8(2).u8(objective)
                .u8(creatureId).u8(0).u8(0).u8(1).toBytes();
    }

    static byte[] thingKeeper(int x, int y, int z, int creatureId, int level, int playerId) {
        return thing(200, new KwdBytes().i32(x).i32(y).i32(z).u16(700).u8(level).u8(1).i32(3000).i32(4).u16(10)
                .u8(creatureId).u8(playerId).toBytes());
    }

    static byte[] thingHeroParty(String name, int id, int[] memberCreatureIds) {
        KwdBytes w = new KwdBytes().str(name, 32).u16(12).u8(id).i32(1).i32(2);
        for (int i = 0; i < 16; i++) {
            int creatureId = i < memberCreatureIds.length ? memberCreatureIds[i] : 0;
            w.bytes(goodData(i, i + 1, i + 2, creatureId, 3, 1, 0));
        }
        return thing(201, w.toBytes());
    }

    static byte[] thingDeadBody(int x, int y, int z, int creatureId, int playerId) {
        return thing(202, new KwdBytes().i32(x).i32(y).i32(z).u16(5).u8(creatureId).u8(playerId).toBytes());
    }

    static byte[] thingEffectGenerator(int x, int y, int[] effectIds, int frequency, int id) {
        KwdBytes w = new KwdBytes().i32(x).i32(y).i32(1).i32(2).u16(3).u16(4);
        for (int effectId : effectIds) {
            w.u16(effectId);
        }
        w.u8(frequency).u8(id).zeros(6);
        return thing(203, w.toBytes());
    }

    static byte[] thingRoom(int x, int y, int direction, int roomType, int playerId) {
        return thing(204, new KwdBytes().i32(x).i32(y).i32(0).u16(1).u8(direction).u8(2).u16(300).u8(roomType).u8(playerId).toBytes());
    }

    static byte[] thingCamera(float px, int flags, int id) {
        KwdBytes w = new KwdBytes().fixed(px).fixed(2f).fixed(3f);
        for (int i = 0; i < 6; i++) {
            w.fixed(i);
        }
        for (int i = 0; i < 9; i++) {
            w.fixed(10 + i);
        }
        w.i32(flags).u16(1).u16(2).u16(3).u16(id);
        return thing(205, w.toBytes());
    }

    // ---- Triggers

    static byte[] triggerGeneric(int type, int repeat, byte[] data8, int id, int next, int child) {
        KwdBytes w = new KwdBytes().bytes(data8).u16(id).u16(next).u16(child).u8(type).u8(repeat);
        return new KwdBytes().i32(213).i32(16).bytes(w.toBytes()).toBytes();
    }

    static byte[] triggerAction(int type, int repeat, byte[] data8, int id, int next, int child) {
        KwdBytes w = new KwdBytes().bytes(data8).u16(id).u16(next).u16(child).u8(type).u8(repeat);
        return new KwdBytes().i32(214).i32(16).bytes(w.toBytes()).toBytes();
    }

    // ---- Variables

    static byte[] variable(int id, int a, int b, int c) {
        return new KwdBytes().i32(id).i32(a).i32(b).i32(c).toBytes();
    }
}
