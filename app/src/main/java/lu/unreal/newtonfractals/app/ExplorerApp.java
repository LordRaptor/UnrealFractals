package lu.unreal.newtonfractals.app;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;

public class ExplorerApp extends Application {

    public static void main(String[] args) {
        launch(args);
    }

    static Scene createScene() {
        return new Scene(new BorderPane(), 1200, 800);
    }

    @Override
    public void start(Stage stage) {
        stage.setTitle("Fractal Explorer");
        stage.setScene(createScene());
        stage.show();
    }
}
