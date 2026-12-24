package lu.unreal.newtonfractals.app;

import javafx.application.Application;
import javafx.stage.Stage;

public class ExplorerApp extends Application {

    private UserSettings settings;
    private ExplorerView view;

    public static void main(String[] args) {
        launch(args);
    }

    /** JavaFX calls this before {@link #start}, on another thread. */
    @Override
    public void init() {
        settings = UserSettings.load(UserFolders.settingsFile(), UserFolders.renders());
    }

    @Override
    public void start(Stage stage) {
        ExplorerModel model = new ExplorerModel();
        model.setOutputSize(settings.outputSize());
        model.setFinalQuality(settings.finalQuality());
        view = new ExplorerView(model, settings, null, new SystemFileViewer(getHostServices()));
        view.attachTo(stage);
        stage.setMinWidth(640);
        stage.setMinHeight(400);
        stage.show();
    }

    /** JavaFX calls this after the last window was closed. */
    @Override
    public void stop() {
        view.close();
        settings.save();
        settings.close();
    }
}
