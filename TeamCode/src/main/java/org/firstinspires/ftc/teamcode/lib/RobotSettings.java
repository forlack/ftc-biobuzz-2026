package org.firstinspires.ftc.teamcode.lib;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * Keeps tunable numbers in settings/robot.json on the robot, so changing one does not need a
 * rebuild.
 *
 * Every {@code public static} (not final) number, boolean or String in the classes you pass
 * in is a setting. At INIT, {@link #load} replaces the code's values with the file's. A
 * missing file, a typo or an unknown name never stops the robot: that value keeps its code
 * default and a warning shows on telemetry. If robot.json cannot be read at all, the backup
 * from the previous save (robot.json.bak) is used instead.
 *
 * Which classes: every class marked {@code @Configurable}, found automatically
 * ({@code new RobotSettings()}). To save: press Save on the Total Chaos Dashboard's Tune tab.
 */
public class RobotSettings {
    /** Tune tab order: by name, with the dashboard's own settings last. */
    public static final Comparator<Class<?>> TAB_ORDER = (a, b) -> {
        boolean aDashboard = a.getName().contains(".dashboard."), bDashboard = b.getName().contains(".dashboard.");
        if (aDashboard != bDashboard) return aDashboard ? 1 : -1;
        return a.getSimpleName().compareTo(b.getSimpleName());
    };

    /** Finds the @Configurable classes. The simulator replaces it with its generated list. */
    private static volatile Supplier<List<Class<?>>> finder = RobotSettings::listedByBuild;
    private static List<Class<?>> found;
    private static String findProblem;

    /** For the simulator (or a test): where the @Configurable classes come from. */
    public static synchronized void setFinder(Supplier<List<Class<?>>> classes) {
        finder = classes;
        found = null;
    }

    /** Every @Configurable class, found once. Never throws: a failed scan finds nothing. */
    public static synchronized List<Class<?>> configurableClasses() {
        if (found == null) {
            List<Class<?>> list;
            try {
                list = new ArrayList<>(finder.get());
            } catch (Throwable error) {
                list = new ArrayList<>();
                findProblem = "No settings found, robot.json is not used: " + error.getMessage();
            }
            found = Collections.unmodifiableList(list);
        }
        return found;
    }

    /** On the robot: the list the build makes (by name, because the simulator has its own). */
    private static List<Class<?>> listedByBuild() {
        try {
            Class<?>[] all = (Class<?>[]) Class.forName("org.firstinspires.ftc.teamcode.generated.ConfigurableClasses")
                    .getField("ALL").get(null);
            List<Class<?>> list = new ArrayList<>(java.util.Arrays.asList(all));
            Collections.sort(list, TAB_ORDER);
            return list;
        } catch (Exception error) {
            throw new IllegalStateException("could not list @Configurable classes: " + error, error);
        }
    }

    /**
     * Marks a public static field that is a live switch, not a setting: never saved, and back to
     * its value in the code at every INIT ({@link #load}), so a switch turned off for a test
     * cannot stay off by accident.
     */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    public @interface NotSaved {}

    /**
     * The class's settings used to be in another class (same field names), such as
     * {@code @RobotSettings.MovedFrom("FieldCentricJava")}. robot.json files saved before the
     * move still work: a value missing from this class's section is taken from the old one.
     * The next Save writes them under the new class.
     */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE)
    public @interface MovedFrom {
        String value();
    }

    /**
     * The setting used to have another name in the same class, such as
     * {@code @RobotSettings.Renamed("INITIAL_SPEED")}: a robot.json saved before the rename still
     * gives its value. The next Save writes the new name.
     */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    public @interface Renamed {
        String value();
    }

    /** The value robot.json has for this setting: its own section, else where it moved from. */
    private static Object inFile(JSONObject file, Class<?> settingsClass, String name) {
        if (file == null) return null;
        JSONObject section = file.optJSONObject(settingsClass.getSimpleName());
        String old = oldName(settingsClass, name);
        if (section != null && section.has(name)) return section.opt(name);
        if (section != null && old != null && section.has(old)) return section.opt(old);
        MovedFrom moved = settingsClass.getAnnotation(MovedFrom.class);
        JSONObject previous = moved == null ? null : file.optJSONObject(moved.value());
        return previous == null ? null : previous.opt(name);
    }

    /** The field's name before a rename, or null. */
    private static String oldName(Class<?> settingsClass, String name) {
        try {
            Renamed renamed = settingsClass.getField(name).getAnnotation(Renamed.class);
            return renamed == null ? null : renamed.value();
        } catch (NoSuchFieldException error) {
            return null;
        }
    }

    /** The field renamed from {@code oldName}, or null. */
    private static String newName(Class<?> settingsClass, String oldName) {
        for (Field field : settingsFields(settingsClass)) {
            Renamed renamed = field.getAnnotation(Renamed.class);
            if (renamed != null && renamed.value().equals(oldName)) return field.getName();
        }
        return null;
    }

    /** When the file was last read or written, so an unchanged file is not read again. */
    private static long loadedStamp = -1;
    /** Each setting's value in the code, captured the first time its class is seen. */
    private static final Map<String, Object> DEFAULTS = new HashMap<>();

    private final Class<?>[] classes;
    private final List<String> warnings = new ArrayList<>();
    private String status = "not loaded";

    /** Every @Configurable class (the usual way). */
    public RobotSettings() {
        this(configurableClasses().toArray(new Class<?>[0]));
    }

    /** Only these classes. */
    public RobotSettings(Class<?>... classes) {
        this.classes = classes;
        synchronized (DEFAULTS) {
            for (Class<?> settingsClass : classes) {
                for (Field field : allFields(settingsClass)) {
                    String key = key(settingsClass, field.getName());
                    if (!DEFAULTS.containsKey(key)) {
                        DEFAULTS.put(key, safeGet(field));
                    }
                }
            }
        }
    }

    /** settings/robot.json in the robot's storage folder. */
    public static File location() {
        return RobotFiles.file("settings/robot.json");
    }

    private static File backup() {
        return new File(location().getPath() + ".bak");
    }

    /**
     * For INIT: live switches back to their code values, then robot.json (or its backup) into
     * the settings classes. Never throws.
     *
     * Only reads when the file changed since the last load or save. Unsaved edits therefore
     * survive a re-INIT; a newly uploaded file wins at the next INIT.
     */
    public synchronized RobotSettings load() {
        resetLiveSwitches();
        return readFile();
    }

    /** Loads saved settings at dashboard startup without resetting an active OpMode's switches.
     * An unchanged file keeps current values, including unsaved live tuning.
     */
    public synchronized RobotSettings loadSaved() {
        return readFile();
    }

    /** Every @RobotSettings.NotSaved switch back to its value in the code. */
    private void resetLiveSwitches() {
        for (Class<?> settingsClass : classes) {
            for (Field field : allFields(settingsClass)) {
                if (!isLive(field)) continue;
                Object fallback;
                synchronized (DEFAULTS) {
                    fallback = DEFAULTS.get(key(settingsClass, field.getName()));
                }
                if (fallback != null) apply(settingsClass, field.getName(), fallback, true);
            }
        }
    }

    private RobotSettings readFile() {
        warnings.clear();
        File location = location();
        if (!location.isFile()) {
            status = "no robot.json yet: using code defaults";
            return this;
        }
        if (location.lastModified() == loadedStamp) {
            status = "robot.json unchanged; keeping current values";
            return this;
        }
        loadedStamp = location.lastModified();
        JSONObject json = read(location);
        String source = location.getName();
        if (json == null && backup().isFile()) {
            json = read(backup());
            source = backup().getName();
        }
        if (json == null) {
            status = "robot.json is broken: using code defaults";
            return this;
        }
        int applied = 0;
        for (Class<?> settingsClass : classes) {
            JSONObject section = json.optJSONObject(settingsClass.getSimpleName());
            if (section != null) {
                Iterator<String> names = section.keys();
                while (names.hasNext()) {
                    String name = names.next();
                    String renamed = newName(settingsClass, name);
                    if (renamed != null) {
                        if (section.has(renamed)) continue;   // the new name wins
                        name = renamed;
                    }
                    String problem = apply(settingsClass, name, section.opt(renamed != null ? oldName(settingsClass, renamed) : name), false);
                    if (problem == null) {
                        applied++;
                    } else {
                        warnings.add(problem);
                    }
                }
            }
            // Saved before the settings moved to this class: take the ones this class has.
            MovedFrom moved = settingsClass.getAnnotation(MovedFrom.class);
            JSONObject old = moved == null ? null : json.optJSONObject(moved.value());
            if (old != null) {
                for (Field field : settingsFields(settingsClass)) {
                    if ((section != null && section.has(field.getName())) || !old.has(field.getName())) continue;
                    String problem = apply(settingsClass, field.getName(), old.opt(field.getName()), false);
                    if (problem == null) applied++; else warnings.add(problem);
                }
            }
        }
        status = "loaded " + applied + " values from " + source;
        return this;
    }

    /** Re-reads robot.json even if it looks unchanged, such as after a dashboard upload. */
    public synchronized RobotSettings reload() {
        loadedStamp = -1;
        return readFile();   // not an INIT: live switches stay as they are
    }

    /**
     * Reports the status and any warnings, for example {@code settings.update(telemetry::addData)}.
     */
    public void update(BiConsumer<String, Object> telemetry) {
        telemetry.accept("Settings", status);
        for (String warning : warnings()) {
            telemetry.accept("Settings warning", warning);
        }
    }

    /** Writes every current value. The previous file becomes robot.json.bak. Never throws. */
    public synchronized void save() {
        try {
            RobotFiles.writeAtomically(location(),
                    (currentJson().toString(2) + "\n").getBytes(StandardCharsets.UTF_8));
            loadedStamp = location().lastModified();   // what is running is what is saved
            status = "saved " + new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
                    .format(new java.util.Date());
        } catch (IOException | JSONException error) {
            status = "SAVE FAILED: " + error.getMessage();
        }
    }

    /**
     * Writes one setting's current value into robot.json and leaves every other saved value as
     * it is, so unsaved Tune edits stay unsaved. Returns null, or why it was not saved. Never
     * throws. A broken robot.json is left alone: its backup may still be good.
     */
    public synchronized String saveOne(Class<?> settingsClass, String name) {
        try {
            File location = location();
            boolean inSync = location.lastModified() == loadedStamp;
            JSONObject json = new JSONObject();
            json.put("version", 1);
            if (location.isFile()) {
                json = read(location);
                if (json == null) {
                    return "robot.json is broken";
                }
            }
            JSONObject section = json.optJSONObject(settingsClass.getSimpleName());
            if (section == null) {
                section = new JSONObject();
                json.put(settingsClass.getSimpleName(), section);
            }
            section.put(name, safeGet(settingsClass.getField(name)));
            RobotFiles.writeAtomically(location, (json.toString(2) + "\n").getBytes(StandardCharsets.UTF_8));
            if (inSync) {
                loadedStamp = location.lastModified();   // still what is running, plus this value
            }
            return null;
        } catch (Exception error) {   // anything: this runs in teleop INIT and must not stop it
            return String.valueOf(error.getMessage());
        }
    }

    public synchronized String status() {
        return status;
    }

    public synchronized List<String> warnings() {
        List<String> all = new ArrayList<>(warnings);
        if (classes.length == 0 && findProblem != null) all.add(0, findProblem);   // never silent
        return all;
    }

    // ---- For the dashboard -------------------------------------------------

    /** Every current value, as robot.json would hold it. */
    public synchronized JSONObject currentJson() throws JSONException {
        JSONObject json = new JSONObject();
        json.put("version", 1);
        for (Class<?> settingsClass : classes) {
            JSONObject section = new JSONObject();
            for (Field field : settingsFields(settingsClass)) {
                section.put(field.getName(), safeGet(field));
            }
            if (section.length() > 0) {
                json.put(settingsClass.getSimpleName(), section);
            }
        }
        return json;
    }

    /**
     * Every setting and live switch, with its type, current value, code default and the value
     * in robot.json (null if the file does not have it). Live switches have "saved": false.
     */
    public synchronized JSONArray describe() throws JSONException {
        JSONObject file = null;
        if (location().isFile()) {
            try {
                file = new JSONObject(RobotFiles.readText(location()));
            } catch (IOException | JSONException ignored) {
                // A broken file just means no "in file" column.
            }
        }
        JSONArray list = new JSONArray();
        for (Class<?> settingsClass : classes) {
            for (Field field : allFields(settingsClass)) {
                boolean saved = isSetting(field);
                JSONObject item = new JSONObject();
                item.put("group", settingsClass.getSimpleName());
                item.put("hidden", settingsClass.isAnnotationPresent(
                        org.firstinspires.ftc.teamcode.dashboard.Configurable.Hidden.class));
                item.put("name", field.getName());
                item.put("type", typeName(field.getType()));
                item.put("value", safeGet(field));
                Object fallback = DEFAULTS.get(key(settingsClass, field.getName()));
                item.put("default", fallback == null ? JSONObject.NULL : fallback);
                item.put("saved", saved);
                Object inFile = inFile(file, settingsClass, field.getName());
                item.put("inFile", inFile == null || !saved ? JSONObject.NULL : inFile);
                list.put(item);
            }
        }
        return list;
    }

    /**
     * A number that changes whenever any setting or live switch changes, however it changed
     * (INIT resetting the switches, a gamepad button, the Tune tab). The Tune tab redraws when
     * it changes. Memory reads only.
     */
    public synchronized int fingerprint() {
        int hash = 17;
        for (Class<?> settingsClass : classes) {
            for (Field field : allFields(settingsClass)) {
                hash = hash * 31 + String.valueOf(safeGet(field)).hashCode();
            }
        }
        return hash;
    }

    /** Changes one setting or live switch now. Returns null, or why it was refused. */
    public synchronized String set(String group, String name, Object value) {
        for (Class<?> settingsClass : classes) {
            if (settingsClass.getSimpleName().equals(group)) {
                return apply(settingsClass, name, value, true);
            }
        }
        return "unknown group " + group;
    }

    // ---- Inside ------------------------------------------------------------

    private JSONObject read(File file) {
        try {
            return new JSONObject(RobotFiles.readText(file));
        } catch (IOException | JSONException error) {
            warnings.add(file.getName() + ": " + error.getMessage());
            return null;
        }
    }

    /** Sets one field. Returns null, or a message saying why the value does not fit. */
    private String apply(Class<?> settingsClass, String name, Object value, boolean allowLive) {
        String label = settingsClass.getSimpleName() + "." + name;
        Field field;
        try {
            field = settingsClass.getField(name);
        } catch (NoSuchFieldException error) {
            return label + " is not in the code (renamed?)";
        }
        if (!(allowLive ? isLive(field) || isSetting(field) : isSetting(field))) {
            return label + " cannot be set from the file";
        }
        try {
            Class<?> type = field.getType();
            if (value instanceof String && type != String.class) {
                value = parse((String) value, type);
            }
            if ((type == double.class || type == float.class) && value instanceof Number) {
                double number = ((Number) value).doubleValue();
                if (Double.isNaN(number) || Double.isInfinite(number)) {
                    throw new IllegalArgumentException();
                }
                if (type == double.class) field.setDouble(null, number);
                else field.setFloat(null, (float) number);
            } else if ((type == int.class || type == long.class) && value instanceof Number
                    && ((Number) value).doubleValue() == Math.rint(((Number) value).doubleValue())) {
                if (type == int.class) field.setInt(null, ((Number) value).intValue());
                else field.setLong(null, ((Number) value).longValue());
            } else if (type == boolean.class && value instanceof Boolean) {
                field.setBoolean(null, (Boolean) value);
            } else if (type == String.class && value instanceof String) {
                field.set(null, value);
            } else {
                throw new IllegalArgumentException();
            }
            return null;
        } catch (IllegalArgumentException | IllegalAccessException error) {
            return label + " = " + value + " is the wrong kind of value; kept " + safeGet(field);
        }
    }

    private static Object parse(String text, Class<?> type) {
        String trimmed = text.trim();
        if (type == boolean.class) {
            if (trimmed.equalsIgnoreCase("true")) return Boolean.TRUE;
            if (trimmed.equalsIgnoreCase("false")) return Boolean.FALSE;
            return text;
        }
        try {
            return Double.parseDouble(trimmed);
        } catch (NumberFormatException error) {
            return text;
        }
    }

    private static List<Field> settingsFields(Class<?> settingsClass) {
        List<Field> fields = new ArrayList<>();
        for (Field field : settingsClass.getDeclaredFields()) {
            if (isSetting(field)) {
                fields.add(field);
            }
        }
        return fields;
    }

    /** Settings and live switches, in source order. */
    private static List<Field> allFields(Class<?> settingsClass) {
        List<Field> fields = new ArrayList<>();
        for (Field field : settingsClass.getDeclaredFields()) {
            if (isSetting(field) || isLive(field)) {
                fields.add(field);
            }
        }
        return fields;
    }

    private static boolean isSetting(Field field) {
        return isEditable(field) && field.getAnnotation(NotSaved.class) == null;
    }

    private static boolean isLive(Field field) {
        return isEditable(field) && field.getAnnotation(NotSaved.class) != null;
    }

    private static boolean isEditable(Field field) {
        int modifiers = field.getModifiers();
        Class<?> type = field.getType();
        return Modifier.isPublic(modifiers) && Modifier.isStatic(modifiers)
                && !Modifier.isFinal(modifiers)
                && (type == double.class || type == float.class || type == int.class
                        || type == long.class || type == boolean.class || type == String.class);
    }

    private static String typeName(Class<?> type) {
        if (type == boolean.class) return "boolean";
        if (type == String.class) return "string";
        if (type == int.class || type == long.class) return "integer";
        return "number";
    }

    private static String key(Class<?> settingsClass, String name) {
        return settingsClass.getName() + "#" + name;
    }

    private static Object safeGet(Field field) {
        try {
            return field.get(null);
        } catch (IllegalAccessException error) {
            return "?";
        }
    }
}
