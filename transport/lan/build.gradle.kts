plugins {
    id("gamenight.kotlin-module")
    // A network of this machine alone, for whatever is tested over one
    `java-test-fixtures`
}

dependencies {
    api(project(":transport:socket"))

    testFixturesApi(testFixtures(project(":transport:socket")))
    testFixturesImplementation(libs.junit)
    testImplementation(testFixtures(project(":platform")))
}

// The app has these as Android resources, which a page cannot be served from
tasks.processResources {
    from(listOf("font", "drawable-nodpi").map { rootDir.resolve("app/src/main/res/$it") }) {
        into("browser")
    }
    from(rootDir.resolve("sounds/raw")) {
        include("dice_*.ogg", "tile_*.ogg", "checker_*.ogg", "chips_*.ogg", "flap_*.ogg", "pigs_*.ogg", "coin_*.ogg", "gem_*.ogg", "marble_*.ogg", "pin_*.ogg", "stone_*.ogg", "blast_*.ogg", "handful_*.ogg", "knock_*.ogg", "bust_*.ogg", "cheer_*.ogg", "taken_*.ogg", "turned_*.ogg", "dropped_*.ogg", "game_over.ogg")
        into("browser")
    }
}
