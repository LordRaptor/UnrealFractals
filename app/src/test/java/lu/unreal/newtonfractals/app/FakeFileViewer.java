package lu.unreal.newtonfractals.app;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Only records what would be shown. */
final class FakeFileViewer implements FileViewer {

    final List<String> calls = new ArrayList<>();

    @Override
    public void open(Path file) {
        calls.add("open " + file);
    }

    @Override
    public void showInFolder(Path file) {
        calls.add("select " + file);
    }
}
