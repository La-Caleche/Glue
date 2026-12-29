package fr.lacaleche.glue.runs.gradle;

import org.gradle.api.provider.Property;

import java.time.Duration;

/** The {@code clientTests} block. */
public interface ClientTestSettings {

    /** How long one launch may take before Gradle stops the game. Ten minutes unless the mod says otherwise. */
    Property<Duration> getTimeout();
}
