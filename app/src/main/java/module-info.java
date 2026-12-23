module lu.unreal.newtonfractals.app {
    requires javafx.controls;
    requires lu.unreal.newtonfractals.core;

    // JavaFX creates the application class by reflection.
    exports lu.unreal.newtonfractals.app to javafx.graphics;
}
