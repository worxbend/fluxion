package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.core.api.Run;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** A real run with some answers replaced, so that a scenario can show any moment of the game without playing to it. */
final class Staged implements InvocationHandler {
    private final Run real;
    private final Map<String, Supplier<?>> answers = new HashMap<>();

    Staged(Run real) {
        this.real = real;
    }

    /** @param method name of a method of {@link Run} without parameters */
    Staged with(String method, Object answer) {
        answers.put(method, () -> answer);
        return this;
    }

    Run run() {
        return (Run) Proxy.newProxyInstance(Run.class.getClassLoader(), new Class<?>[] {Run.class}, this);
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        Supplier<?> answer = args == null ? answers.get(method.getName()) : null;
        if (answer != null) {
            return answer.get();
        }
        try {
            return method.invoke(real, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
