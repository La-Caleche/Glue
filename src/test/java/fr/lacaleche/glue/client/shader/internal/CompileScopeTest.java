package fr.lacaleche.glue.client.shader.internal;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompileScopeTest {

    @Test
    void aMessageWithoutAnOpenLogIsLeftToTheGame() {
        assertFalse(CompileScope.record("Couldn't compile {}", "minecraft:core/entity"));
    }

    @Test
    void messagesAreFormattedAsTheGameWouldLogThem() {
        CompileScope log = new CompileScope();

        log.during(() -> CompileScope.record("Couldn't compile {} shader for pipeline ({}): {}", "vertex", "glue:a", "0:3 oops"));
        log.during(() -> CompileScope.record("Couldn't compile pipeline ({}): ", "glue:a", new Exception("no such uniform")));

        assertEquals("""
                Couldn't compile vertex shader for pipeline (glue:a): 0:3 oops
                Couldn't compile pipeline (glue:a): no such uniform""", log.text());
    }

    @Test
    void aTaskOnAnotherThreadWritesToTheLogItWasGivenTo() {
        CompileScope first = new CompileScope();
        CompileScope second = new CompileScope();
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            CompletableFuture<Void> one = CompletableFuture.runAsync(() -> CompileScope.record("one"), first.wrapping(executor));
            CompletableFuture<Void> two = CompletableFuture.runAsync(() -> CompileScope.record("two"), second.wrapping(executor));
            CompletableFuture.allOf(one, two).join();
            assertFalse(CompletableFuture.supplyAsync(() -> CompileScope.record("three"), executor).join());
        }

        assertEquals("one", first.text());
        assertEquals("two", second.text());
    }

    @Test
    void onlyTheThreadsOfAnAbandonedCompileSeeItAbandoned() {
        CompileScope abandoned = new CompileScope();
        abandoned.abandon();

        assertTrue(abandoned.during(CompileScope::isAbandoned));
        assertFalse(new CompileScope().during(CompileScope::isAbandoned));
        assertFalse(CompileScope.isAbandoned());
    }
}
