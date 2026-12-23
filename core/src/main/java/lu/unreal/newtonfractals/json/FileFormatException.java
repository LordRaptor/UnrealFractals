package lu.unreal.newtonfractals.json;

/** The content of a file cannot be used. The message says why, in words meant for the user. */
public final class FileFormatException extends Exception {

    public FileFormatException(String message) {
        super(message);
    }
}
