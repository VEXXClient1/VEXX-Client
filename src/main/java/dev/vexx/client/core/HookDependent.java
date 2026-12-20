package dev.vexx.client.core;

/** A module that only works if a Minecraft hook (mixin) runs. See {@link HookStatus}. */
public interface HookDependent {
    /** One of the ids in {@link HookStatus}. */
    String hook();
}
