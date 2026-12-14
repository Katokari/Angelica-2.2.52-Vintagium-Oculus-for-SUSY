package net.coderbot.iris.gl.uniform;

import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.state.ValueUpdateNotifier;
import net.coderbot.iris.vendored.joml.Vector3i;

import java.util.function.Supplier;

public class Vector3IntegerJomlUniform extends Uniform {
    private final Supplier<Vector3i> value;
    private Vector3i cachedValue;

    Vector3IntegerJomlUniform(int location, Supplier<Vector3i> value) {
        this(location, value, null);
    }

    Vector3IntegerJomlUniform(int location, Supplier<Vector3i> value, ValueUpdateNotifier notifier) {
        super(location, notifier);
        this.cachedValue = null;
        this.value = value;
    }

    @Override
    public void update() {
        updateValue();

        if (notifier != null) {
            notifier.setListener(this::updateValue);
        }
    }

    private void updateValue() {
        Vector3i newValue = value.get();

        if (cachedValue == null || !newValue.equals(cachedValue)) {
            if (cachedValue == null) {
                cachedValue = new Vector3i(newValue);
            } else {
                cachedValue.set(newValue);
            }
            IrisRenderSystem.uniform3i(this.location, newValue.x, newValue.y, newValue.z);
        }
    }
}
