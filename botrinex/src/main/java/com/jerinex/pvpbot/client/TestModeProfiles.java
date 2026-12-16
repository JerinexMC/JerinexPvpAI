package com.jerinex.pvpbot.client;

import java.util.Base64;

/**
 * Compact tick-by-tick input recordings used by /testmode.
 *
 * Each decoded recording is a sequence of input masks:
 * forward, back, left, right, jump, sprint-key, attack, actual-sprinting.
 * The stored data is run-length encoded as (mask, tick-count) byte pairs.
 */
final class TestModeProfiles {
    private static final String[] ENCODED = {
        "IAMoAakIKAMqAyIEJgQkAqEGaAIuASYBJAKlAaEDqQvpAWgBLgEkAqUDoQRjASICoQnxATABIAGhCGABYgEiBKEI4QJjASMEoQdjAWIBIwGhCLEB8QFwASAHoQPhAWgCIgEmASQCoQnhAWIBIgKhAqkHaAFuASQCtQGxAqEI4QFiASIBIwGhCOEB8QGhASAFoQTxAbEBoQIgCGABcAGxAaUCoQIgBGABYgIiASoBKAKpAqEDYAFqASYBJAKlA6EEqQLpAWgBPAE0AaUCoQrhAWIBIgGhA6kG6QK1A6UFJAJmAWIBIgEqASgCqQXpAWgBagEkA6UBoQZiASICoQpxAqEM4QFjAWIBIgOhCOEBYwFiASIBIwGhCPECoQcgA2ACoQKxA6EBIAVgAeEBoREgA2AB4QKxA6ECIARiAiIDIAKhC2EBYAEgASgBKgEiASQBpQKhBeEBYgEiAbEDoQYjAWICIgOhBuEB8QEwASADoQixA6EIaAIiASYBJAOlAqEE4QKhAbECoQQgAiIBYgIiA6EH4QKhAbEKoQFhAiACIgWhA+EDsQOhCqkB6QFoAi4BJASlA6EHYwFiASYBJAGlA6EBqQQoASoDKAKpCmgBagEuASQCpQahCuEBYgEiAiMBoQhiAiIBIAGpAqEDqQXpAeUBtQOlBSQCZgIiASoBKAKpBmgCLgEkAqUFoQWxAqEEIwFiAyIGIwGhA+EBYgEiAqEEqQTpAfkBuQGpASAIoQHhAWIBIgMkA6UBoQfhAvEBMQGxAaEGIgFiAiICJgEkAqUF5QFmASICoQKpA6EEqQK5AbEBoQjpAWgBKgEmAiQFpQPlAmIBIgKhAqkLKAFoAWABsQOhAyACIgMgAaEDsQKhBGABYgEiAiABoQfhAWIBIgOhCOECsQKhASAHYAEiAyACoQbhAfEBsQGhC2gCKgImAiQDpQTlAWIBIgKhBqkC6QH5ATgBIAYkAqUC5QHhASIDIAGhCakDuQGxBakHoQOxBKEDIAEAESACJAalBLEDoQKxCwBHIAMiCSACAFI=",
        "IAIkA6UIJAEgBwBFIAQAQCARACIgASQBJgMkAqUH5QEiAiABpQOhBeEBaAEoASoBJgEkAqEK6QFoASoCIgEgAqEHYwFiASIBoQKpBqEB4QH1AbUCpQMkASYCIgIgAaEHqQHpAWgBLgEkAqUDoQKpBLkCsQGhCGEBZAEkA6UH5QFgASAFqQfhAWABIAOhDGABYgEiAqEJYgKhAbEDoQYiAWICIgQjAaEF4QHxATABIAehA+EBYwEiAqEJ8QIgCKED8QIgBqEHsQOhCGACIgIgAqUFoQKpASgBKgIoAqkIaAFqASYBJAOlDCQBZgFiASICIAGhBqkFoQbxA6ECIAEkAiYCJAEgAaEJ8QKhGPEBcAFgASAGoQWxBKEHqQFoAWoBIgEmASQFpQKhBbECIAYiAWICIgMgAaEBqQdoAWABJgEkA6UEoQhgAWIBIgIgAqEDIAKhBuECqQEoAqEEqQRoAiYBJAOlBKEDqQG5AbECoQbhAWIBJgEkA6UGoQGpAekBaAEqAS4BJAOlA6EG4QJiASICIAGhB2gCKgEgAqEI4QHxAXABIAehAmABYgEiCiYDJAKlAqEBqQHpAWgBagEuASYBJAKlAaEH4QFoASgBKgEiASACoQpgAWIBIgIgAaEH4QFgASADoQGlBKEE4QHxATABIAWhAyABaAFqASoBKAKpAqECpQLlArUCpQGhBSACYgMiA6ECqQOhAeEBYAFkASQBpQgkAWYCIAEoAaEHqQFoAWoBIgEmASQEpQGhBuEDsQKhDuECsQKhDOEBYwFiASIBoQnhArEDoQQgAqEJ4QKxA6EL6QFoAiYBJAKlAaEJ4QKxA6EIYgIiASABoQKpA6EDYgIkAqUJ5QHxAbEBoQIgBKED4QFiAiIBoQOpBaEB4QJjASICoQzhAvEBsQGhBCAEYAHhAbECoQYgAqEJ4QKhAbEDoQYgAWAB4QGxA6ER4QHxAqEK4QHxAbEBoQ/hAfEBsQGhCOECsQOhBeECoQ/hAqEDsQGhCeEB8QGxAaEV4QHxAbEBoQnhAfEBsQKhB+ECsQKhCfECsQGhEuEBYQExASEBoQYiAWIDIgKhAqUG5QFiASIBIAGhCOEB8QHhAaEJ4QKxA6EH4QLxAbEBoQjhA6EQ4QHxAbEBoQ7hA6EK4QKhDuECoRHhAqEO4QOhDuEDoQ5gAqELYAJiASICJgEkAqUDoQLhAekBaAEoASoBIgEkAqUBoQIgAgAyIAYiBiADABc="
    };

    private static final byte[][] PROFILES = {
        decode(ENCODED[0]),
        decode(ENCODED[1])
    };

    private TestModeProfiles() {}

    static int profileCount() {
        return PROFILES.length;
    }

    static int length(int profile) {
        return PROFILES[profile].length;
    }

    static int maskAt(int profile, int tick) {
        byte[] data = PROFILES[profile];
        return Byte.toUnsignedInt(data[Math.floorMod(tick, data.length)]);
    }

    private static byte[] decode(String encoded) {
        byte[] pairs = Base64.getDecoder().decode(encoded);
        int total = 0;
        for (int i = 1; i < pairs.length; i += 2) {
            total += Byte.toUnsignedInt(pairs[i]);
        }
        byte[] expanded = new byte[total];
        int out = 0;
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            byte mask = pairs[i];
            int count = Byte.toUnsignedInt(pairs[i + 1]);
            for (int j = 0; j < count; j++) expanded[out++] = mask;
        }
        return expanded;
    }
}
