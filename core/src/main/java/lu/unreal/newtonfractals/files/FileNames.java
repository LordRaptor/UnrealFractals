package lu.unreal.newtonfractals.files;

import java.util.regex.Pattern;

/** Which names files and directories can have. */
public final class FileNames {

    private static final Pattern FORBIDDEN = Pattern.compile("[\\\\/:*?\"<>|\\p{Cntrl}]");
    /** Names of devices, which Windows recognizes with any ending. */
    private static final Pattern RESERVED = Pattern.compile("(?i)(con|prn|aux|nul|conin\\$|conout\\$|(com|lpt)[0-9¹²³]) *(\\..*)?");

    private FileNames() {
    }

    /** Whether this is a name, not a path, that can be used on every operating system. The rules of Windows are the strictest. */
    public static boolean isPortable(String name) {
        return !name.isBlank() && name.equals(name.strip()) && !name.endsWith(".")
                && !FORBIDDEN.matcher(name).find() && !RESERVED.matcher(name).matches();
    }
}
