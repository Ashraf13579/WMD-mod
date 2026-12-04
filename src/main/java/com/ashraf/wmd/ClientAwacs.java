package com.ashraf.wmd;

import java.util.ArrayList;
import java.util.List;

public final class ClientAwacs {

    private ClientAwacs() {}

    private static final List<AwacsContactsPayload> LAST = Statics.client(new ArrayList<>());
    private static long receivedAt = Long.MIN_VALUE;
    static final long STALE_MS = 3_000L;

    static void onReceive(AwacsContactsPayload p) {
        synchronized (LAST) {
            LAST.clear();
            if (!p.contacts().isEmpty()) LAST.add(p);
        }
        receivedAt = System.currentTimeMillis();
    }

    public static boolean online() { return System.currentTimeMillis() - receivedAt <= STALE_MS; }

    public static List<AwacsContactsPayload.Contact> contacts() {
        synchronized (LAST) {
            if (LAST.isEmpty() || System.currentTimeMillis() - receivedAt > STALE_MS) return List.of();
            return LAST.get(0).contacts();
        }
    }
}
