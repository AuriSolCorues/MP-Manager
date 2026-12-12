package io.github.abdurazaaqmohammed.feature.rive;

import android.content.Context;

import app.rive.runtime.kotlin.core.Rive;

/**
 * Single synchronized initialization path for the Rive runtime.
 *
 * <p>The viewer initializes from an IO thread while the thumbnail renderer
 * used to initialize from the UI thread behind its own unsynchronized flag,
 * so the two could race a double {@code Rive.init}. Both callers now go
 * through {@link #ensureInitialized(Context)} (volatile + double-checked
 * locking).</p>
 */
public final class RiveRuntime {

    private static volatile boolean initialized;

    private RiveRuntime() {
    }

    public static void ensureInitialized(Context context) {
        if (initialized || context == null) return;
        synchronized (RiveRuntime.class) {
            if (initialized) return;
            Rive.INSTANCE.init(context.getApplicationContext(),
                    Rive.INSTANCE.getDefaultRendererType());
            initialized = true;
        }
    }
}
