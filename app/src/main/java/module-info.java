module lu.unreal.fractals.app {
    requires javafx.controls;
    requires lu.unreal.fractals.core;

    // JavaFX creates the application class by reflection.
    exports lu.unreal.fractals.app to javafx.graphics;
}
