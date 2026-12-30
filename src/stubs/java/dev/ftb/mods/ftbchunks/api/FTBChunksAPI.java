package dev.ftb.mods.ftbchunks.api;
/** Compile-only signatures of FTB Chunks 2101.1.22. */
public class FTBChunksAPI {
    public static API api() { throw new AssertionError(); }
    public interface API { boolean isManagerLoaded(); ClaimedChunkManager getManager(); }
}
