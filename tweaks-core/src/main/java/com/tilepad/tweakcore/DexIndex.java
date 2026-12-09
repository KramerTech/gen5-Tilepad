package com.tilepad.tweakcore;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Just enough of a DEX file (or the DEX inside an ODEX) to answer two questions by name, the way
 * porter maps one build onto another: a class's static int constants (an AIDL stub's TRANSACTION_
 * codes, HEVManager's flags), and whether a class has a method of a given name. Tilepad's own; no
 * Android APIs, so it runs in host tests and over the archived firmware images.
 */
public final class DexIndex {
    private static final byte[] ODEX = {'d', 'e', 'y', '\n'}, DEX = {'d', 'e', 'x', '\n'};
    private final byte[] data;
    /** Where the DEX starts in data: 0 for a DEX, the header's offset for an ODEX. */
    private final int base;
    private final int strings, stringOff, types, typeOff, protos, protoOff, methods, methodOff, fields, fieldOff, classes, classOff;
    private final Map<Integer, String> stringCache = new HashMap<>();

    private DexIndex(byte[] data, int base) {
        this.data = data; this.base = base;
        strings = u4(0x38); stringOff = u4(0x3c);
        types = u4(0x40); typeOff = u4(0x44);
        protos = u4(0x48); protoOff = u4(0x4c);
        fields = u4(0x50); fieldOff = u4(0x54);
        methods = u4(0x58); methodOff = u4(0x5c);
        classes = u4(0x60); classOff = u4(0x64);
    }

    /** The DEX in an ODEX 036 file, or a plain DEX; null for anything else. */
    public static DexIndex of(byte[] file) {
        if (file == null || file.length < 0x70) return null;
        int base;
        if (starts(file, ODEX)) {
            base = le(file, 8);
            if (base < 0 || base + 0x70 > file.length || !starts(file, base, DEX)) return null;
        } else if (starts(file, DEX)) base = 0;
        else return null;
        return new DexIndex(file, base);
    }

    /** Each static int (or short, byte, char) constant of the class, by field name; null if the class isn't defined here. */
    public Map<String, Integer> intConstants(String descriptor) {
        int type = typeIndex(descriptor);
        if (type < 0) return null;
        for (int i = 0; i < classes; i++) {
            int def = classOff + i * 32;
            if (u4(def) != type) continue;
            Map<String, Integer> out = new LinkedHashMap<>();
            int dataOff = u4(def + 24), valuesOff = u4(def + 28);
            if (dataOff == 0 || valuesOff == 0) return out;
            // The static fields, in order; their values are the encoded array's first entries.
            int[] at = {dataOff};
            int staticFields = uleb(at);
            uleb(at); uleb(at); uleb(at);
            int[] fieldIds = new int[staticFields];
            for (int f = 0, id = 0; f < staticFields; f++) { id += uleb(at); uleb(at); fieldIds[f] = id; }
            int[] v = {valuesOff};
            int count = uleb(v);
            for (int f = 0; f < Math.min(count, staticFields); f++) {
                int head = data[base + v[0]++] & 0xff, kind = head & 0x1f, arg = head >> 5;
                // byte 0x00, short 0x02, char 0x03, int 0x04: little-endian, arg + 1 bytes.
                if (kind == 0x00 || kind == 0x02 || kind == 0x03 || kind == 0x04) {
                    long value = 0;
                    for (int b = 0; b <= arg; b++) value |= (long) (data[base + v[0] + b] & 0xff) << (8 * b);
                    if (kind != 0x03) { int bits = 8 * (arg + 1); value = (value << (64 - bits)) >> (64 - bits); }
                    out.put(fieldName(fieldIds[f]), (int) value);
                }
                skipValue(v, kind, arg);
            }
            return out;
        }
        return null;
    }

    /** Whether any method named so is declared for the class (a method_id with that class and name). */
    public boolean hasMethod(String descriptor, String name) {
        int type = typeIndex(descriptor);
        if (type < 0) return false;
        for (int i = 0; i < methods; i++) {
            int id = methodOff + i * 8;
            if (u2(id) == type && name.equals(string(u4(id + 4)))) return true;
        }
        return false;
    }

    /**
     * The method's signature, "(II)V" style; null when the class has no such method, "*" when it has
     * several of that name with different signatures.
     */
    public String signature(String descriptor, String name) {
        int type = typeIndex(descriptor);
        if (type < 0) return null;
        String found = null;
        for (int i = 0; i < methods; i++) {
            int id = methodOff + i * 8;
            if (u2(id) != type || !name.equals(string(u4(id + 4)))) continue;
            String signature = proto(u2(id + 2));
            if (found != null && !found.equals(signature)) return "*";
            found = signature;
        }
        return found;
    }

    private String proto(int index) {
        int at = protoOff + index * 12, params = u4(at + 8);
        StringBuilder out = new StringBuilder("(");
        if (params != 0) for (int i = 0, n = u4(params); i < n; i++) out.append(typeName(u2(params + 4 + i * 2)));
        return out.append(')').append(typeName(u4(at + 4))).toString();
    }

    private String typeName(int type) { return string(u4(typeOff + type * 4)); }

    private int typeIndex(String descriptor) {
        for (int i = 0; i < types; i++) if (descriptor.equals(string(u4(typeOff + i * 4)))) return i;
        return -1;
    }

    private String fieldName(int field) { return string(u4(fieldOff + field * 8 + 4)); }

    /** A string_id's value: the names here are ASCII, so MUTF-8 reads as Latin-1. */
    private String string(int index) {
        if (index < 0 || index >= strings) return "";
        String cached = stringCache.get(index);
        if (cached != null) return cached;
        int[] at = {u4(stringOff + index * 4)};
        uleb(at);
        int start = base + at[0], end = start;
        while (end < data.length && data[end] != 0) end++;
        String value = new String(data, start, end - start, StandardCharsets.ISO_8859_1);
        stringCache.put(index, value);
        return value;
    }

    /** Past one encoded_value (its header already read). */
    private void skipValue(int[] at, int kind, int arg) {
        switch (kind) {
            case 0x1c: { int n = uleb(at); for (int i = 0; i < n; i++) nested(at); return; } // array
            case 0x1d: { uleb(at); int n = uleb(at); for (int i = 0; i < n; i++) { uleb(at); nested(at); } return; } // annotation
            case 0x1e: case 0x1f: return; // null, boolean: no bytes
            default: at[0] += arg + 1;
        }
    }

    private void nested(int[] at) {
        int head = data[base + at[0]++] & 0xff;
        skipValue(at, head & 0x1f, head >> 5);
    }

    private int uleb(int[] at) {
        int value = 0, shift = 0, b;
        do { b = data[base + at[0]++] & 0xff; value |= (b & 0x7f) << shift; shift += 7; } while ((b & 0x80) != 0 && shift < 35);
        return value;
    }

    private int u4(int off) { return le(data, base + off); }
    private int u2(int off) { return (data[base + off] & 0xff) | (data[base + off + 1] & 0xff) << 8; }
    private static int le(byte[] b, int off) {
        return (b[off] & 0xff) | (b[off + 1] & 0xff) << 8 | (b[off + 2] & 0xff) << 16 | (b[off + 3] & 0xff) << 24;
    }
    private static boolean starts(byte[] b, byte[] magic) { return starts(b, 0, magic); }
    private static boolean starts(byte[] b, int off, byte[] magic) {
        for (int i = 0; i < magic.length; i++) if (b[off + i] != magic[i]) return false;
        return true;
    }
}
