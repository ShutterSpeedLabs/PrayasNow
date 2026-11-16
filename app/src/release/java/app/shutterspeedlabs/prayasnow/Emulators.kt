package app.shutterspeedlabs.prayasnow

internal fun configureEmulators() = Unit

internal var emulatorBootstrap: String = "release build"
    private set

internal val emulatorConfigured: Boolean
    get() = false
