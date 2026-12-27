package fr.lacaleche.glue.client.options;

/** How much an option weighs on the frame. The options screen does not show it. */
public enum OptionImpact {
    LOW,
    MEDIUM,
    HIGH,
    /** Depends on the values the option sets, as a preset's does. */
    VARIES
}
