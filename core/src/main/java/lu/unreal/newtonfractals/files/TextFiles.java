package lu.unreal.newtonfractals.files;

import lu.unreal.newtonfractals.json.FileFormatException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Reads small files that may be damaged, or something else entirely. */
public final class TextFiles {

    /** Real files have a few kilobytes. */
    private static final int MAX_FILE_SIZE = 1 << 20;

    private TextFiles() {
    }

    /** @param meaning what the file should be, for the message if it is too large, such as "a scene" */
    public static String read(Path file, String meaning) throws IOException, FileFormatException {
        byte[] content;
        try (InputStream in = Files.newInputStream(file)) {
            content = in.readNBytes(MAX_FILE_SIZE + 1);
        }
        if (content.length > MAX_FILE_SIZE) {
            throw new FileFormatException("The file is too large to be " + meaning);
        }
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString();
        } catch (CharacterCodingException e) {
            throw new FileFormatException("The file is damaged or not a JSON file");
        }
    }
}
