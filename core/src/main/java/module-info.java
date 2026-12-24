module lu.unreal.fractals.core {
    requires transitive com.google.gson;

    exports lu.unreal.fractals.coloring;
    exports lu.unreal.fractals.engine;
    exports lu.unreal.fractals.export;
    exports lu.unreal.fractals.files;
    exports lu.unreal.fractals.fractal;
    exports lu.unreal.fractals.fractal.escape;
    exports lu.unreal.fractals.fractal.mandelbrot;
    exports lu.unreal.fractals.fractal.newton;
    exports lu.unreal.fractals.job;
    exports lu.unreal.fractals.json;
    exports lu.unreal.fractals.math;
    exports lu.unreal.fractals.scene;
    exports lu.unreal.fractals.storage;
}
