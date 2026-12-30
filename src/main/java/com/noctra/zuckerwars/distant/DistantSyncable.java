package com.noctra.zuckerwars.distant;

/**
 * An entity that can be drawn beyond vanilla tracking range (Phase A item 1). The server packs whatever the renderer needs
 * (phase, state, animation ids...) into an int[]; the client applies it to a local proxy copy of the entity.
 */
public interface DistantSyncable {
    int[] distantState();

    /** Client only: apply state to the proxy. Must not touch the server or other entities. */
    void applyDistantState(int[] state);

    /** Client only: marks the proxy instance (renderer switches to the fog-guarded distant render type). */
    void setDistantProxy(boolean proxy);

    boolean isDistantProxy();
}
