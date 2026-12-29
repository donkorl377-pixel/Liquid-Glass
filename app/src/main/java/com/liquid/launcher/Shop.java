package com.liquid.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** What Glass Strike 3D sells, for coins earned by playing. No real money anywhere. */
class Shop {
    static final int OUTFIT = 0, SKIN = 1, EMOTE = 2, FACE = 3, HAIR = 4, HELMET = 5, PACK = 6, CHUTE = 7, RIDE = 8;
    static final String[] KINDS = {"Outfit", "Gun skin", "Emote", "Face", "Hair", "Helmet", "Bag", "Chute", "Ride"};
    /** How many choices travel with a player: face, hair, helmet, bag, chute and ride, in that order. */
    static final int STYLES = 6;

    static class Item {
        final String id, name;
        final int kind, price, look;
        /** Outfit: top, legs, trim, hair. Skin: the metal colour. Emote: its number. */
        final int[] value;

        Item(String id, String name, int kind, int price, int look, int... value) {
            this.id = id;
            this.name = name;
            this.kind = kind;
            this.price = price;
            this.look = look;
            this.value = value;
        }
    }

    static final Item[] ITEMS = {
            new Item("sand0", "Old wraps", OUTFIT, 0, 0, 0xFFC9AD7F, 0xFFB69867, 0xFF8E7A52, 0xFFAD9468),
            new Item("sand1", "Royal linen", OUTFIT, 250, 0, 0xFFF1E8CF, 0xFFE2D4AE, 0xFFD4A017, 0xFF1F4E8C),
            new Item("sand2", "Shadow wraps", OUTFIT, 400, 0, 0xFF3B3540, 0xFF2A2530, 0xFF7A3FB0, 0xFF241F2B),
            new Item("silver0", "Training top", OUTFIT, 0, 1, 0xFFEDF1F7, 0xFF1C2029, 0xFF4C5868, 0xFFC9D4E2),
            new Item("silver1", "Sky racer", OUTFIT, 250, 1, 0xFF2D7FF9, 0xFF101828, 0xFFFFFFFF, 0xFFB7E3FF),
            new Item("silver2", "Rose gold", OUTFIT, 400, 1, 0xFFF4A6B8, 0xFF3A2A32, 0xFFD9A066, 0xFFFFE3EA),
            new Item("night0", "Long coat", OUTFIT, 0, 2, 0xFF23252D, 0xFF17181D, 0xFFC22B3A, 0xFF0E0E12),
            new Item("night1", "Jungle ops", OUTFIT, 250, 2, 0xFF3E5A34, 0xFF2B3A24, 0xFFC8B46A, 0xFF2A1C10),
            new Item("night2", "White phantom", OUTFIT, 400, 2, 0xFFE9ECF2, 0xFFB9C0CC, 0xFF32D7FF, 0xFFF5F7FA),
            new Item("gun0", "Standard steel", SKIN, 0, -1, 0xFF2B2E35),
            new Item("gun1", "Crimson", SKIN, 150, -1, 0xFF9E1C2C),
            new Item("gun2", "Glass blue", SKIN, 300, -1, 0xFF27B7E8),
            new Item("gun3", "Solid gold", SKIN, 600, -1, 0xFFE0AE2B),
            new Item("gun4", "Glacier", SKIN, 500, -1, Figure.GLACIER),
            new Item("gun5", "Fire", SKIN, 700, -1, Figure.FIRE),
            new Item("emote0", "Wave", EMOTE, 0, -1, 0),
            new Item("emote1", "Salute", EMOTE, 100, -1, 1),
            new Item("emote2", "Victory jump", EMOTE, 200, -1, 2),
            new Item("emote3", "Dance", EMOTE, 350, -1, 3),
            new Item("emote4", "Clap", EMOTE, 150, -1, 4),
            new Item("emote5", "Robot", EMOTE, 250, -1, 5),
            new Item("emote6", "Spin", EMOTE, 300, -1, 6),
            new Item("emote7", "Flex", EMOTE, 200, -1, 7),
            new Item("emote8", "Cheer", EMOTE, 150, -1, 8),
            new Item("emote9", "Bow", EMOTE, 0, -1, 9),
            // Face: skin, eyes, mouth shape. A skin of 0 keeps the character's own.
            new Item("face0", "Own face", FACE, 0, -1, 0, 0xFF17181D, 0),
            new Item("face1", "Deep bronze", FACE, 0, -1, 0xFF6B4129, 0xFF17181D, 1),
            new Item("face2", "Warm brown", FACE, 0, -1, 0xFF9C6642, 0xFF2A1A0E, 2),
            new Item("face3", "Golden tan", FACE, 100, -1, 0xFFC98E62, 0xFF3A2A18, 1),
            new Item("face4", "Fair", FACE, 100, -1, 0xFFF2CDB8, 0xFF2F5FA8, 0),
            new Item("face5", "Green eyed", FACE, 150, -1, 0xFFDBA988, 0xFF1F8A4C, 2),
            // Hair: shape, colour. Shape -1 keeps the character's own.
            new Item("hair0", "Own hair", HAIR, 0, -1, -1, 0xFF241A14),
            new Item("hair1", "Short crop", HAIR, 0, -1, 0, 0xFF17120E),
            new Item("hair2", "Big curls", HAIR, 150, -1, 1, 0xFF1C1F3A),
            new Item("hair3", "Mohawk", HAIR, 200, -1, 2, 0xFFD6342C),
            new Item("hair4", "Long braids", HAIR, 200, -1, 3, 0xFF2A1C10),
            new Item("hair5", "Silver bun", HAIR, 250, -1, 4, 0xFFD5DCE6),
            // Helmet: shape, shell, trim. Shape -1 is bare headed.
            new Item("helm0", "No helmet", HELMET, 0, -1, -1, 0xFF888888, 0xFF888888),
            new Item("helm1", "Field helmet", HELMET, 0, -1, 0, 0xFF4E5B3C, 0xFF2E3526),
            new Item("helm2", "Royal guard", HELMET, 350, -1, 1, 0xFF3A55C8, 0xFFF2C94C),
            new Item("helm3", "Visor", HELMET, 300, -1, 2, 0xFF2B2F38, 0xFF32D7FF),
            new Item("helm4", "Bunny", HELMET, 400, -1, 3, 0xFFF28BC1, 0xFFFFE3F1),
            new Item("helm5", "Gold mask", HELMET, 500, -1, 4, 0xFFE0AE2B, 0xFF22252B),
            // Bag: shape, cloth, trim. Shape -1 is no bag.
            new Item("pack0", "No bag", PACK, 0, -1, -1, 0xFF888888, 0xFF888888),
            new Item("pack1", "Field pack", PACK, 0, -1, 0, 0xFF6B7350, 0xFF454B33),
            new Item("pack2", "Night pack", PACK, 200, -1, 0, 0xFF23252D, 0xFFC22B3A),
            new Item("pack3", "Winter wings", PACK, 500, -1, 1, 0xFFC9D4E2, 0xFF4AA8E5),
            new Item("pack4", "Rocket", PACK, 450, -1, 2, 0xFFD9651F, 0xFFC9D2DE),
            // Parachute: two colours and a shape.
            new Item("chute0", "Red and white", CHUTE, 0, -1, 0xFFE5322B, 0xFFF2F4F7, 0),
            new Item("chute1", "Army green", CHUTE, 0, -1, 0xFF66733F, 0xFF56622F, 0),
            new Item("chute2", "Rainbow", CHUTE, 300, -1, 0xFFFFD34E, 0xFF32D7FF, 1),
            new Item("chute3", "Night sky", CHUTE, 250, -1, 0xFF232A5C, 0xFF8A5CF0, 0),
            new Item("chute4", "Tiger", CHUTE, 350, -1, 0xFFE8861F, 0xFF1D1A17, 0),
            // Ride finish: paint and trim, for the car, jeep and bike you drive. 0 keeps the one you find.
            new Item("ride0", "As found", RIDE, 0, -1, 0, 0xFF2B2E35),
            new Item("ride1", "Desert gold", RIDE, 400, -1, 0xFFD9B35A, 0xFF2F5FD0),
            new Item("ride2", "Midnight", RIDE, 300, -1, 0xFF1B1E2B, 0xFF8A5CF0),
            new Item("ride3", "Hot pink", RIDE, 300, -1, 0xFFE5488F, 0xFFFFFFFF),
            new Item("ride4", "Ice white", RIDE, 350, -1, 0xFFEAF4FB, 0xFF4AC8F0),
            new Item("ride5", "Inferno", RIDE, 600, -1, 0xFF7A1410, 0xFFFF7A00),
            // Later arrivals stay at the end, so the numbers above never move.
            // A price below nothing marks a reward for the month's rank.
            new Item("emote10", "Shuffle", EMOTE, 300, -1, 10),
            new Item("emote11", "Floss", EMOTE, 400, -1, 11),
            new Item("emote12", "Champion", EMOTE, -1, -1, 12),
            new Item("helm6", "Samurai", HELMET, 450, -1, 5, 0xFF8E1B1B, 0xFFE0AE2B),
            new Item("helm7", "Astronaut", HELMET, 550, -1, 6, 0xFFEDF1F7, 0xFF32D7FF),
            new Item("helm8", "Gold laurel", HELMET, -1, -1, 7, 0xFFF2C94C, 0xFFFFE9A0),
            new Item("pack5", "Teddy", PACK, 400, -1, 3, 0xFFB07B47, 0xFFE8C9A0),
            new Item("pack6", "Katana", PACK, 500, -1, 4, 0xFF23252D, 0xFFC22B3A),
            new Item("pack7", "Champion wings", PACK, -1, -1, 1, 0xFFF2C94C, 0xFFFFFFFF),
            new Item("sand3", "Desert ranger", OUTFIT, 500, 0, 0xFF8A6A3E, 0xFF4F4A32, 0xFFE8B84B, 0xFF2A1C10),
            new Item("silver3", "Neon runner", OUTFIT, 500, 1, 0xFF15161F, 0xFF20222E, 0xFF39FF9C, 0xFFFF4FD8),
            new Item("night3", "Crimson ninja", OUTFIT, 600, 2, 0xFF8E1520, 0xFF1A1014, 0xFFF2C94C, 0xFF0E0E12),
    };

    /** The place in ITEMS of the first, free, choice of a kind. */
    static int first(int kind) {
        for (int i = 0; i < ITEMS.length; i++) if (ITEMS[i].kind == kind) return i;
        return 0;
    }

    /** An item number from another phone, made safe: it must be of the kind asked for. */
    static Item of(int index, int kind) {
        return index >= 0 && index < ITEMS.length && ITEMS[index].kind == kind ? ITEMS[index] : ITEMS[first(kind)];
    }

    static int[] plain() {
        int[] style = new int[STYLES];
        for (int i = 0; i < STYLES; i++) style[i] = first(FACE + i);
        return style;
    }

    static Item find(String id) {
        for (Item i : ITEMS) if (i.id.equals(id)) return i;
        return null;
    }

    /** The items of one kind; outfits only for the chosen character. */
    static List<Item> shelf(int kind, int look) {
        List<Item> out = new ArrayList<>();
        for (Item i : ITEMS) if (i.kind == kind && (kind != OUTFIT || i.look == look)) out.add(i);
        return out;
    }

    static boolean owns(Set<String> owned, Item i) {
        return i.price == 0 || owned.contains(i.id);
    }

    /** Coins for one match. */
    static int reward(int knockouts, boolean won) {
        return 20 + knockouts * 25 + (won ? 150 : 0);
    }
}
