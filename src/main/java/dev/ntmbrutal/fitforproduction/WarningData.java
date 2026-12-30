package dev.ntmbrutal.fitforproduction;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Running warnings and smothered fires, so that leaving and coming back does not clear them. */
final class WarningData extends SavedData {

    private record Entry(int warned, boolean smothered) {}

    private final Long2ObjectOpenHashMap<Entry> entries = new Long2ObjectOpenHashMap<>();

    static WarningData of(ServerLevel level) {
        var storage = level.getDataStorage();
        var factory = new Factory<>(WarningData::new, WarningData::load);
        WarningData data = storage.get(factory, FitForProduction.ID);
        if (data == null) {
            data = new WarningData();
            WarningData old = storage.get(factory, FitForProduction.OLD_ID);
            if (old != null && !old.entries.isEmpty()) {
                data.entries.putAll(old.entries);
                data.setDirty();
            }
            storage.set(FitForProduction.ID, data);
        }
        return data;
    }

    private static WarningData load(CompoundTag tag, HolderLookup.Provider registries) {
        WarningData data = new WarningData();
        for (Tag each : tag.getList("machines", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) each;
            data.entries.put(entry.getLong("pos"), new Entry(entry.getInt("warned"), entry.getBoolean("smothered")));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        entries.forEach((pos, entry) -> {
            CompoundTag each = new CompoundTag();
            each.putLong("pos", pos);
            each.putInt("warned", entry.warned);
            each.putBoolean("smothered", entry.smothered);
            list.add(each);
        });
        tag.put("machines", list);
        return tag;
    }

    void restore(Machine machine) {
        Entry entry = entries.get(machine.pos.asLong());
        if (entry == null) return;
        machine.warned = entry.warned;
        machine.smothered = entry.smothered;
    }

    void save(Machine machine) {
        if (machine.warned == 0 && !machine.smothered) forget(machine);
        else {
            entries.put(machine.pos.asLong(), new Entry(machine.warned, machine.smothered));
            setDirty();
        }
    }

    void forget(Machine machine) {
        if (entries.remove(machine.pos.asLong()) != null) setDirty();
    }
}
