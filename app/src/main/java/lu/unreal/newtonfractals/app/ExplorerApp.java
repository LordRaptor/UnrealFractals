package lu.unreal.newtonfractals.app;

import javafx.application.Application;
import javafx.stage.Stage;

public class ExplorerApp extends Application {

    private ExplorerView view;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        view = new ExplorerView(new ExplorerModel());
        view.attachTo(stage);
        stage.setMinWidth(640);
        stage.setMinHeight(400);
        stage.show();
    }

    /** JavaFX calls this after the last window was closed. */
    @Override
    public void stop() {
        view.close();
    }
}
