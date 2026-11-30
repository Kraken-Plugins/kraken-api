package com.kraken.api.simulation.data;

/**
 * A loaded content pack: one encounter's mechanics tables with its behaviours bound. Packs load through
 * {@link MechanicsData#load} with their own resource root.
 */
public interface ContentPack {
    /**
     * The pack's name: its block name in npcs.json.
     * @return the name
     */
    String name();

    /**
     * The pack's tables.
     * @return the data
     */
    MechanicsData data();
}
