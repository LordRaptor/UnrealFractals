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
        stage.titleProperty().bind(view.document().titleProperty());
        stage.setScene(view.scene());
        stage.setMinWidth(640);
        stage.setMinHeight(400);
        stage.setOnCloseRequest(event -> {
            if (!view.document().mayDiscard()) {
                event.consume(); // keeps the window open
            }
        });
        stage.show();
    }

    /** JavaFX calls this after the last window was closed. */
    @Override
    public void stop() {
        view.close();
    }
}
