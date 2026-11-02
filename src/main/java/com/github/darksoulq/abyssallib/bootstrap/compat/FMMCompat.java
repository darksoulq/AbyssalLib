package com.github.darksoulq.abyssallib.bootstrap.compat;

import com.github.darksoulq.abyssallib.AbyssalLib;
import com.github.darksoulq.abyssallib.server.event.internal.FMMEvents;

public class FMMCompat {
    public static void enable() {
        AbyssalLib.EVENT_BUS.register(new FMMEvents());
    }
}
