package fr.lacaleche.glue.client.shader.internal;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.slf4j.helpers.FormattingTuple;
import org.slf4j.helpers.MessageFormatter;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * One pipeline's compile, as the threads working for it see it: it keeps what the game says of that compile, and can
 * tell it to stop. The game only logs why a pipeline does not compile, so mixins offer each of those messages to
 * {@link #record}, which keeps the ones that come from a thread working {@linkplain #during inside a scope}. The
 * stages of one compile run one after the other, on different threads.
 */
@Environment(EnvType.CLIENT)
public final class CompileScope {

    private static final ThreadLocal<CompileScope> CURRENT = new ThreadLocal<>();

    private final List<String> messages = new ArrayList<>();
    private volatile boolean abandoned;

    /** Runs {@code work} inside this scope, on this thread. */
    public <T> T during(Supplier<T> work) {
        CURRENT.set(this);
        try {
            return work.get();
        } finally {
            CURRENT.remove();
        }
    }

    /** {@code executor}, with the tasks it runs inside this scope. */
    public Executor wrapping(Executor executor) {
        return task -> executor.execute(() -> during(() -> {
            task.run();
            return null;
        }));
    }

    /** Asks the rest of the compile to stop before the driver compiles anything. */
    public void abandon() {
        abandoned = true;
    }

    /** Everything kept so far, a message per line. */
    public synchronized String text() {
        return String.join("\n", messages);
    }

    synchronized void add(String message) {
        messages.add(message);
    }

    /**
     * Keeps a message the game is about to log, with its exception's message if the last argument is one.
     *
     * @return false when this thread works in no scope, so that the game logs it itself
     */
    public static boolean record(String pattern, Object... arguments) {
        CompileScope scope = CURRENT.get();
        if (scope == null) return false;

        FormattingTuple message = MessageFormatter.arrayFormat(pattern, arguments);
        Throwable failure = message.getThrowable();
        scope.add(failure == null ? message.getMessage() : message.getMessage().stripTrailing() + " " + failure.getMessage());
        return true;
    }

    /** Whether the compile this thread works for was {@linkplain #abandon abandoned}. */
    public static boolean isAbandoned() {
        CompileScope scope = CURRENT.get();
        return scope != null && scope.abandoned;
    }
}
