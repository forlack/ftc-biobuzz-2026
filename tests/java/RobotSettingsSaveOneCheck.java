import java.nio.file.Files;
import java.nio.file.Path;
import org.firstinspires.ftc.teamcode.lib.RobotFiles;
import org.firstinspires.ftc.teamcode.lib.RobotSettings;
import org.json.JSONObject;

/** saveOne (teleop INIT alliance switch): writes one value, keeps the rest, survives a reload. */
public class RobotSettingsSaveOneCheck {
    public static class Alliance {
        public static String ALLIANCE = "RED";
    }

    public static class Tuning {
        public static double RPM = 100;
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        System.out.println("ok: " + what);
    }

    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("ftc-settings-saveone");
        RobotFiles.setRoot(root.toFile());
        Path file = root.resolve("settings/robot.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"version\":1,\"Alliance\":{\"ALLIANCE\":\"RED\"},\"Tuning\":{\"RPM\":700}}");

        RobotSettings settings = new RobotSettings(Alliance.class, Tuning.class).load();
        check(Tuning.RPM == 700 && Alliance.ALLIANCE.equals("RED"), "INIT loads robot.json");

        Tuning.RPM = 725;   // an unsaved Tune tab edit
        Alliance.ALLIANCE = "BLUE";
        check(settings.saveOne(Alliance.class, "ALLIANCE") == null, "saveOne reports success");
        JSONObject saved = new JSONObject(Files.readString(file));
        check(saved.getJSONObject("Alliance").getString("ALLIANCE").equals("BLUE"), "the alliance is in robot.json");
        check(saved.getJSONObject("Tuning").getDouble("RPM") == 700, "the unsaved RPM edit stays unsaved");
        check(Files.isRegularFile(root.resolve("settings/robot.json.bak")), "the previous file is kept as robot.json.bak");

        new RobotSettings(Alliance.class, Tuning.class).load();
        check(Tuning.RPM == 725, "a re-INIT keeps the unsaved edit (the file is not re-read)");

        // A power cycle: the code defaults, then robot.json.
        Alliance.ALLIANCE = "RED";
        Tuning.RPM = 100;
        java.lang.reflect.Field loadedStamp = RobotSettings.class.getDeclaredField("loadedStamp");
        loadedStamp.setAccessible(true);
        loadedStamp.setLong(null, -1);   // a fresh app has read nothing yet
        new RobotSettings(Alliance.class, Tuning.class).load();
        check(Alliance.ALLIANCE.equals("BLUE") && Tuning.RPM == 700, "after a power cycle: BLUE, and the saved RPM");

        Files.writeString(file, "{ broken");
        byte[] backup = Files.readAllBytes(root.resolve("settings/robot.json.bak"));
        String problem = settings.saveOne(Alliance.class, "ALLIANCE");
        check(problem != null, "a broken robot.json is not overwritten: " + problem);
        check(Files.readString(file).equals("{ broken")
                && java.util.Arrays.equals(backup, Files.readAllBytes(root.resolve("settings/robot.json.bak"))),
                "the broken file and its good backup are both untouched");

        Files.delete(file);
        Files.delete(root.resolve("settings/robot.json.bak"));
        check(settings.saveOne(Alliance.class, "ALLIANCE") == null
                && new JSONObject(Files.readString(file)).getJSONObject("Alliance").getString("ALLIANCE").equals("BLUE"),
                "no robot.json yet: it is created with the alliance");

        System.out.println("PASS: saveOne");
    }
}
