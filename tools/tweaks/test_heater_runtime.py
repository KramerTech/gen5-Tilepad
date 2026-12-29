"""Run TweaksRuntime's Automatic Heaters and Automatic Ventilation car-start and passenger paths against deterministic fixtures."""
from pathlib import Path
import shutil
import subprocess

ROOT = Path(__file__).resolve().parents[2]
work = ROOT / "build/heater-runtime-contract"
if work.exists():
    shutil.rmtree(work)
work.mkdir(parents=True)

stubs = {
    "android/os/SystemClock": "public class SystemClock { public static long now = 100000; public static long elapsedRealtime() { return now; } }",
    "android/os/Looper": "public class Looper { public static void prepareMainLooper() {} public static Looper myLooper() { return new Looper(); } public static void loop() {} }",
    "android/os/Process": "public class Process { public static int myPid() { return 1234; } }",
    "android/os/IBinder": "public interface IBinder {}",
    "android/os/Handler": """import java.util.*; public class Handler {
 private static final List<Object[]> q = new ArrayList<>();
 public Handler() {} public Handler(Looper l) {}
 public boolean post(Runnable r) { return postDelayed(r, 0); }
 public boolean postDelayed(Runnable r, long d) { q.add(new Object[]{r, SystemClock.now + d}); return true; }
 public void removeCallbacks(Runnable r) { q.removeIf(x -> x[0] == r); }
 public void drain() { for (boolean again = true; again;) { again = false; for (Object[] x : new ArrayList<>(q)) if ((Long) x[1] <= SystemClock.now && q.remove(x)) { ((Runnable) x[0]).run(); again = true; } } }
 public void advance(long ms) { SystemClock.now += ms; drain(); }
 public void reset() { q.clear(); }
}""",
    "android/os/FileObserver": """public abstract class FileObserver {
 public static final int MOVED_TO = 1, CLOSE_WRITE = 2;
 public FileObserver(String p, int m) {}
 public abstract void onEvent(int event, String path);
 public void startWatching() {}
}""",
    "android/content/Context": "public class Context { public android.content.ContentResolver getContentResolver() { return new android.content.ContentResolver(); } }",
    "android/content/ContentResolver": "public class ContentResolver { public void registerContentObserver(Object u, boolean d, android.database.ContentObserver o) {} }",
    "android/content/IntentFilter": "public class IntentFilter { public IntentFilter() {} public IntentFilter(String a) {} public void addAction(String a) {} }",
    "android/content/Intent": "public class Intent { public static final String ACTION_TIME_CHANGED = \"t\", ACTION_TIMEZONE_CHANGED = \"tz\", ACTION_DATE_CHANGED = \"d\", ACTION_SCREEN_ON = \"s\"; }",
    "android/content/BroadcastReceiver": "public abstract class BroadcastReceiver { public abstract void onReceive(Context c, Intent i); }",
    "android/database/ContentObserver": "public abstract class ContentObserver { public ContentObserver(android.os.Handler h) {} public void onChange(boolean s) {} }",
    "android/provider/Settings": "public class Settings { public static class System { public static Object getUriFor(String n) { return n; } } }",
    "android/app/Instrumentation": "public class Instrumentation {}",
    "com/tilepad/tweakcore/ClimateController": """import android.os.Handler; public class ClimateController {
 public static boolean buckled;
 public ClimateController(Handler h) {}
 public void configure(boolean sync, boolean driverOnly) {}
 public static boolean passengerBuckled() { return buckled; }
}""",
    "com/tilepad/tweakcore/ProjectionController": "import android.content.*; import android.os.*; public class ProjectionController { public ProjectionController(Context c, Handler h) {} public void configure(boolean on) {} }",
    "com/tilepad/tweakcore/ChargeAwayController": "import android.content.*; public class ChargeAwayController { public ChargeAwayController(Context c) {} public void configure(Config c) {} }",
    "com/tilepad/tweakcore/VehicleLocationSource": "class VehicleLocationSource { static void listen(boolean on) {} }",
    "com/tilepad/tweakcore/DstController": "public class DstController { public static long update(Config c, long now) { return Long.MAX_VALUE; } }",
    "com/tilepad/tweakcore/TweaksCommand": "public class TweaksCommand { public static Config config = new Config(new java.util.Properties()); public static Config load() { return config; } public static void recover() {} }",
    "com/tilepad/tweakcore/Platform": """import java.io.*; import java.util.*;
public class Platform {
 public static final File STATE = new File(System.getProperty("fixture.state"));
 // Tilepad 2's LivePatch side, which these scenarios don't reach.
 public static final File LIVE = STATE;
 public static final String HOME = STATE.getPath();
 public static final LivePatchTweaks.Car PACKAGES = null;
 public static String stockHash(String path) { return ""; }
 public static void publish(String name, Properties p) {}
 public static Set<String> livePatchOutputs() { return new HashSet<>(); }
 public static String boot = "boot-1";
 public static double tempC = 30.0;
 /** Readings returned before tempC, one per read, for a temperature that changes between reads; NaN is no valid reading. */
 public static final List<Double> later = new ArrayList<>();
 public static boolean valid = true;
 public static int reads;
 public static int drvOpt = 6, astOpt = 6, wheelOpt = 1;
 public static boolean ignition = true;
 /** The wheel heater: on once a request gets through; the first wheelDrops requests are dropped (#79), and wheelUnread makes it unreadable. */
 public static boolean wheelHeats, wheelUnread;
 public static int wheelDrops;
 public static final List<int[]> commands = new ArrayList<>();
 public static final Map<String, String> statuses = new LinkedHashMap<>();
 public static Firmware.Release vehicle() { return Firmware.SUPPORTED[0]; }
 public static void requireVehicle() {}
 public static void requireTweak(String id, Config c) {}
 public static void requireFeature(String feature) {}
 public static void initialize() { STATE.mkdirs(); }
 public static String boot() { return boot; }
 public static boolean ignitionOn() { return ignition; }
 public static String property(String n) { return ""; }
 public static String exec(String... args) {
  if ("dumpsys".equals(args[0]) && "com.hkmc.micom.datc".equals(args[1])) {
   reads++;
   double c = later.isEmpty() ? tempC : later.remove(0);
   if (!valid || Double.isNaN(c)) return "  AmbientTempC : 0xff\\n  mAmbientTempC: -40.00\\n";
   return String.format(Locale.US, "  AmbientTempC : 0x52\\n  mAmbientTempC: %.2f\\n", c);
  }
  throw new AssertionError(Arrays.toString(args));
 }
 public static int integer(String svc, String desc, int tx, int... args) throws IOException {
  Firmware.Usm usm = vehicle().usm;
  if (tx == usm.driverFitted) return drvOpt;
  if (tx == usm.passengerFitted) { if (astOpt < 0) throw new IOException("no reply"); return astOpt; }
  if (tx == usm.wheelFitted) return wheelOpt;
  if (tx == usm.wheelInf || tx == usm.wheelStep1 || tx == usm.wheelStep2) {
   if (wheelUnread) throw new IOException("no reply");
   return tx == usm.wheelInf ? 1 : tx == usm.wheelStep1 && wheelHeats ? 1 : 0;
  }
  throw new AssertionError("Unexpected integer tx: " + tx);
 }
 public static void command(String svc, String desc, int tx, int... vals) {
  commands.add(new int[]{tx, vals[0]});
  if (tx == 16 && vals[0] == 1) { if (wheelDrops > 0) wheelDrops--; else wheelHeats = true; }
 }
 public static void status(String id, String msg) {
  statuses.put(id, msg);
  try (Writer w = new OutputStreamWriter(new FileOutputStream(new File(STATE, "status-" + id)), "UTF-8")) { w.write(msg); } catch (IOException e) { throw new UncheckedIOException(e); }
 }
 /** What each tweak started this drive: "<id>.<key>" to its values; a null key starts a new drive's record. */
 public static final Map<String, String> started = new LinkedHashMap<>();
 public static void started(String id, String key, String value) {
  if (key == null) started.keySet().removeIf(k -> k.startsWith(id + "."));
  else started.put(id + "." + key, value);
 }
}""",
}

for name, body in stubs.items():
    p = work / "src" / f"{name}.java"
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text("package " + name.rsplit("/", 1)[0].replace("/", ".") + ";\n" + body)

test = work / "src/com/tilepad/tweakcore/HeaterRuntimeTest.java"
test.write_text("""package com.tilepad.tweakcore;
import java.io.*; import java.lang.reflect.*; import java.util.*; import android.os.*;
public class HeaterRuntimeTest {
 static final Firmware.Usm USM = Firmware.SUPPORTED[0].usm;
 static final Handler h = new Handler();
 static int boots;
 static void check(boolean ok, String msg) { if (!ok) throw new AssertionError(msg + "; commands " + commands() + "; statuses " + Platform.statuses); }
 static String commands() { StringBuilder b = new StringBuilder(); for (int[] c : Platform.commands) b.append(c[0] == USM.driverHeat ? "driver" : c[0] == USM.passengerHeat ? "passenger" : c[0] == 16 ? "wheel" : "tx" + c[0]).append('=').append(c[1]).append(' '); return b.toString().trim(); }
 static String status(String id) { String s = Platform.statuses.get(id); return s == null ? "" : s; }
 static TweaksRuntime newRuntime() throws Exception {
  Constructor<TweaksRuntime> c = TweaksRuntime.class.getDeclaredConstructor(); c.setAccessible(true);
  TweaksRuntime rt = c.newInstance();
  Field f = TweaksRuntime.class.getDeclaredField("handler"); f.setAccessible(true); f.set(rt, h);
  Method m = TweaksRuntime.class.getDeclaredMethod("beginHeaters"); m.setAccessible(true); m.invoke(rt);
  return rt;
 }
 static Config config(String... pairs) {
  Config c = new Config(new Properties());
  for (int i = 0; i < pairs.length; i += 2) c.set(pairs[i], pairs[i + 1]);
  TweaksCommand.config = c; return c;
 }
 /** A head-unit boot with the car on at tempC, both front seats heated and ventilated and a heated wheel unless set after. */
 static void boot(double tempC) {
  h.reset(); Platform.boot = "boot-" + ++boots; Platform.tempC = tempC; Platform.later.clear(); Platform.valid = true; Platform.reads = 0;
  Platform.drvOpt = 6; Platform.astOpt = 6; Platform.wheelOpt = 1; Platform.ignition = true; ClimateController.buckled = false;
  Platform.wheelHeats = false; Platform.wheelUnread = false; Platform.wheelDrops = 0;
  Platform.commands.clear(); Platform.statuses.clear();
 }
 /** The service starts, sees the car on, and reads the temperature three seconds later. */
 static TweaksRuntime start() throws Exception { TweaksRuntime rt = newRuntime(); h.drain(); h.advance(3000); return rt; }
 /** Time passing a second at a time, for timers that reschedule themselves. */
 static void pass(long ms) { for (long t = 0; t < ms; t += 1000) h.advance(1000); }
 public static void main(String[] args) throws Exception {
  Platform.STATE.mkdirs();
  File heatWait = new File(Platform.STATE, "heaters-passenger"), ventWait = new File(Platform.STATE, "ventilation-passenger");

  // 1. Automatic Heaters alone, cold: driver seat and wheel at once, the passenger seat once buckled. Nothing from Automatic Ventilation.
  boot(5.0); config("heaters", "true", "passenger", "true", "driverLevel", "2"); start();
  check(commands().equals("driver=7 wheel=1") && heatWait.isFile(), "1: heaters alone heat the driver seat and wheel, then wait for the passenger");
  check(status("heaters").equals("Driver seat (2 Medium): request accepted. Steering wheel: turning on. Passenger seat: waiting for the front passenger to buckle up."), "1: waiting status");
  ClimateController.buckled = true; h.advance(1000);
  check(commands().equals("driver=7 wheel=1 passenger=8") && !heatWait.exists(), "1: the passenger seat heats once buckled");
  // The wheel is read back two seconds after its request, and its sentence in the status updated.
  h.advance(1000);
  check(status("heaters").equals("Driver seat (2 Medium): request accepted. Steering wheel: on. Passenger seat (3 High, front passenger buckled up): request accepted."), "1: heaters status");
  check(!Platform.statuses.containsKey("ventilation") && !ventWait.exists(), "1: ventilation off says and does nothing");
  // What each started, for Tweaks' cards: level, the temperature it read (tenths C) and the threshold it met.
  check("2 50 100".equals(Platform.started.get("heaters.driver")) && "50 100".equals(Platform.started.get("heaters.wheel"))
    && "3 50 100".equals(Platform.started.get("heaters.passenger")), "1: started records " + Platform.started);

  // 2. Automatic Heaters alone, warm: skipped as before; a warm start ventilates nothing while Automatic Ventilation is off.
  boot(33.0); config("heaters", "true", "passenger", "true"); start();
  check(Platform.commands.isEmpty() && status("heaters").equals("Skipped this drive: the outdoor temperature is above every threshold switched on.") && !heatWait.exists(), "2: heaters alone skip a warm start");
  check(Platform.started.isEmpty(), "2: a new car start clears the last one's records");
  check(!Platform.statuses.containsKey("ventilation"), "2: ventilation off says nothing");

  // 3. Automatic Ventilation alone (Heaters off), 30.0 C: 2 Medium for the driver seat, its default selection; no wheel, no heaters status.
  boot(30.0); config("ventilation", "true"); start();
  check(commands().equals("driver=4"), "3: ventilation alone ventilates the driver seat at Medium");
  check(status("ventilation").equals("Driver seat (2 Medium): request accepted."), "3: ventilation status");
  check("2 300 300".equals(Platform.started.get("ventilation.driver")), "3: started record " + Platform.started);
  check(!Platform.statuses.containsKey("heaters") && !ventWait.exists(), "3: heaters off says nothing");

  // 4. Its own seats: Automatic Heaters' seat choices don't select seats here, and the other way round.
  boot(28.0); config("ventilation", "true", "ventDriver", "false", "driver", "true", "passenger", "true"); start();
  check(Platform.commands.isEmpty() && status("ventilation").equals("Skipped: no seats selected."), "4: the heaters' seats aren't ventilated");

  // 5. Below every threshold: nothing.
  boot(26.9); config("ventilation", "true", "ventPassenger", "true"); start();
  check(Platform.commands.isEmpty() && status("ventilation").equals("Skipped this drive: the outdoor temperature is below every threshold switched on."), "5: below the Low threshold");

  // 6. A driver seat that is ventilated and a passenger seat that is only heated: the passenger seat is skipped and says why.
  boot(27.0); Platform.astOpt = 2; config("ventilation", "true", "ventPassenger", "true"); start();
  check(commands().equals("driver=3"), "6: only the ventilated seat");
  check(status("ventilation").equals("Driver seat (1 Low): request accepted. Passenger seat: skipped (it isn't ventilated on this car)."), "6: unventilated passenger seat reported");
  // Neither seat ventilated, and a seat the car doesn't report.
  boot(35.0); Platform.drvOpt = 2; Platform.astOpt = -1; config("ventilation", "true", "ventPassenger", "true"); start();
  check(Platform.commands.isEmpty(), "6: no ventilated seat, no request");
  check(status("ventilation").equals("Driver seat: skipped (it isn't ventilated on this car). Passenger seat: skipped (the car didn't say whether it's ventilated)."), "6: both seats reported");

  // 7. The passenger seat waits for the seat belt, across a restart of the service, and takes the level the temperature calls for when they buckle up.
  boot(32.5); config("ventilation", "true", "ventPassenger", "true"); start();
  check(commands().equals("driver=5") && ventWait.isFile(), "7: driver at High, passenger waiting");
  check(status("ventilation").equals("Driver seat (3 High): request accepted. Passenger seat: waiting for the front passenger to buckle up."), "7: waiting status");
  h.advance(60000); check(commands().equals("driver=5"), "7: still waiting a minute later");
  h.reset(); newRuntime(); h.drain(); Platform.tempC = 30.0;
  check(commands().equals("driver=5"), "7: a service restart requests nothing again");
  ClimateController.buckled = true; h.advance(1000);
  check(commands().equals("driver=5 passenger=4") && !ventWait.exists(), "7: passenger ventilated after the restart, once buckled, at the level 30.0 C calls for");
  check(status("ventilation").equals("Driver seat (3 High): request accepted. Passenger seat (2 Medium, front passenger buckled up): request accepted."), "7: final status");
  h.advance(10000); check(Platform.commands.size() == 2, "7: requested once");

  // 8. Nobody buckles up before the car is turned off: the passenger seat stays off.
  boot(30.0); config("ventilation", "true", "ventPassenger", "true"); start();
  Platform.ignition = false; h.advance(2000);
  check(commands().equals("driver=4") && !ventWait.exists(), "8: passenger never ventilated");
  check(status("ventilation").equals("Driver seat (2 Medium): request accepted. Passenger seat: not ventilated (no one buckled up before the car was turned off)."), "8: status");
  // Turned off in Tweaks during the wait.
  boot(30.0); Config waiting = config("ventilation", "true", "ventPassenger", "true"); start();
  waiting.set("ventPassenger", "false"); ClimateController.buckled = true; h.advance(1000);
  check(commands().equals("driver=4") && status("ventilation").endsWith("Passenger seat: not ventilated (turned off in Tweaks)."), "8: unchecked during the wait");

  // 9. Both tweaks on, cold: Automatic Heaters does exactly what it does alone (1.), and nothing is ventilated.
  boot(5.0); config("heaters", "true", "passenger", "true", "driverLevel", "2", "ventilation", "true", "ventPassenger", "true"); start();
  ClimateController.buckled = true; h.advance(2000);
  check(commands().equals("driver=7 wheel=1 passenger=8"), "9: heaters unchanged with ventilation on");
  check(status("heaters").equals("Driver seat (2 Medium): request accepted. Steering wheel: on. Passenger seat (3 High, front passenger buckled up): request accepted."), "9: heaters status unchanged");
  check(status("ventilation").startsWith("Skipped this drive: it's cold enough for Automatic Heaters") && !ventWait.exists(), "9: ventilation stands back");

  // 10. Both on, warm: Automatic Heaters skips as it does alone (2.), and the seats are ventilated.
  boot(33.0); config("heaters", "true", "passenger", "true", "ventilation", "true", "ventPassenger", "true"); ClimateController.buckled = true; start(); h.advance(1000);
  check(commands().equals("driver=5 passenger=5"), "10: ventilation with heaters on");
  check(status("heaters").equals("Skipped this drive: the outdoor temperature is above every threshold switched on.") && !heatWait.exists(), "10: heaters skip");
  // Both on, mild: neither.
  boot(20.0); config("heaters", "true", "ventilation", "true"); start();
  check(Platform.commands.isEmpty() && status("heaters").startsWith("Skipped this drive") && status("ventilation").startsWith("Skipped this drive"), "10: mild start");

  // 11. Overlapping thresholds (heat at or below 28.0 C, ventilate from 27.0 C) at 27.5 C: heating wins, nothing is ventilated.
  boot(27.5); config("heaters", "true", "threshold", "280", "passenger", "true", "ventilation", "true", "ventPassenger", "true"); ClimateController.buckled = true; start(); h.advance(5000);
  check(commands().equals("driver=8 wheel=1 passenger=8"), "11: heating wins");
  check(status("ventilation").startsWith("Skipped this drive: it's cold enough for Automatic Heaters") && !ventWait.exists(), "11: ventilation says why");
  // The same settings just above the heaters' threshold: ventilated, not heated.
  boot(28.1); config("heaters", "true", "threshold", "280", "ventilation", "true"); start();
  check(commands().equals("driver=3"), "11: above the overlap ventilation runs");
  // The temperature crosses the heaters' threshold between the two readings: the start that heated still doesn't ventilate.
  boot(28.5); Platform.later.add(27.5); config("heaters", "true", "threshold", "280", "ventilation", "true"); start();
  check(commands().equals("driver=8 wheel=1") && Platform.reads == 2, "11: a start that heated is never ventilated");
  check(status("ventilation").startsWith("Skipped this drive: it's cold enough for Automatic Heaters"), "11: and says why");
  // The heaters' first reading isn't valid yet: ventilation waits for their decision instead of reading ahead of them.
  boot(27.5); Platform.later.add(Double.NaN); Platform.later.add(28.5); config("heaters", "true", "threshold", "280", "ventilation", "true"); start(); h.advance(3000);
  check(Platform.commands.isEmpty() && Platform.reads == 3, "11: ventilation doesn't read ahead of the heaters");
  check(status("heaters").startsWith("Skipped this drive: the outdoor temperature is above") && status("ventilation").startsWith("Skipped this drive: it's cold enough"), "11: each says why");
  // With the same overlap and Automatic Heaters off, its threshold doesn't hold ventilation back.
  boot(27.5); config("threshold", "280", "ventilation", "true"); start();
  check(commands().equals("driver=3"), "11: heaters off, its threshold is ignored");

  // 12. The head unit stays on while the car is turned off and on again: each car start is handled once, by the weather then.
  boot(5.0); config("heaters", "true", "ventilation", "true"); start();
  check(commands().equals("driver=8 wheel=1"), "12: cold start heats");
  Platform.commands.clear(); Platform.ignition = false; h.advance(2000);
  Platform.tempC = 28.0; Platform.ignition = true; h.advance(2000); h.advance(3000);
  check(commands().equals("driver=3"), "12: the next, warm start ventilates at Low");
  h.advance(30000); check(Platform.commands.size() == 1, "12: once per car start");
  // Turned on in Tweaks mid-drive: nothing until the next car start.
  boot(33.0); Config late = config(); start(); late.set("ventilation", "true"); h.advance(10000);
  check(Platform.commands.isEmpty() && !Platform.statuses.containsKey("ventilation"), "12: enabling applies from the next car start");
  Platform.ignition = false; h.advance(2000); Platform.ignition = true; h.advance(2000); h.advance(3000);
  check(commands().equals("driver=5"), "12: the next car start ventilates");

  // 14. Per-level thresholds: the passenger seat's level comes from the temperature read again when they buckle up.
  String[] levels = {"heaters", "true", "wheel", "false", "driver1", "false", "driver2", "false", "driver3", "false",
    "passenger1", "true", "passenger2", "true", "passenger3", "true", "passenger1At", "128", "passenger2At", "100", "passenger3At", "72"};
  boot(5.0); config(levels); start();
  check(Platform.commands.isEmpty() && heatWait.isFile(), "14: cold enough at the start, so the passenger seat waits");
  // Tweaks shows "No Passenger" on the level the start's reading met (High at 5.0 C) until someone buckles up.
  check("3 50 72".equals(Platform.started.get("heaters.passengerWaiting")), "14: waiting record " + Platform.started);
  Platform.tempC = 11.0; ClimateController.buckled = true; h.advance(1000);
  check("buckled".equals(Platform.started.get("heaters.passengerWaiting")), "14: buckled clears the waiting record");
  check(commands().equals("passenger=6") && "1 110 128".equals(Platform.started.get("heaters.passenger")), "14: warmer at the buckle, so Low");
  check(status("heaters").equals("Passenger seat (1 Low, front passenger buckled up): request accepted."), "14: status");
  // Warmer than every threshold by then: not heated.
  boot(5.0); config(levels); start(); Platform.tempC = 13.0; ClimateController.buckled = true; h.advance(1000);
  check(Platform.commands.isEmpty() && status("heaters").endsWith("it was warmer than every threshold switched on).") && !heatWait.exists(), "14: warm by the buckle");
  // No valid reading at the buckle: the car start's decides.
  boot(5.0); config(levels); start(); Platform.valid = false; ClimateController.buckled = true; h.advance(1000);
  check(commands().equals("passenger=8"), "14: the car start's reading when none can be read at the buckle");
  // Too warm at the car start for every passenger level: no wait at all.
  boot(14.0); config(levels); start();
  check(!heatWait.exists() && status("heaters").equals("Skipped this drive: the outdoor temperature is above every threshold switched on."), "14: no wait on a warm start");

  // 13. No valid outside temperature within two minutes: nothing changes that drive. One arriving late in the wait still counts.
  boot(33.0); Platform.valid = false; config("ventilation", "true"); start();
  check(status("ventilation").equals("The car was turned on. Waiting up to two minutes for a valid outdoor temperature."), "13: waiting");
  for (int i = 0; i < 45; i++) h.advance(3000);
  check(Platform.commands.isEmpty() && status("ventilation").startsWith("Skipped this drive: no valid outdoor temperature arrived within two minutes"), "13: gave up");
  Platform.valid = true; h.advance(30000); check(Platform.commands.isEmpty(), "13: and stays that way for the drive");
  boot(33.0); Platform.valid = false; config("ventilation", "true"); start(); h.advance(60000);
  Platform.valid = true; h.advance(3000);
  check(commands().equals("driver=5"), "13: a temperature a minute in is used");
  // The car is turned off during the wait.
  boot(33.0); Platform.valid = false; config("ventilation", "true"); start(); Platform.ignition = false; h.advance(2000);
  check(status("ventilation").equals("Nothing was ventilated because the car was turned off before a valid outdoor temperature arrived."), "13: turned off while waiting");
  Platform.valid = true; h.advance(10000); check(Platform.commands.isEmpty(), "13: the wait ended with the drive");
  // With both on, ventilation lets the heaters read first and then makes its own reading.
  boot(33.0); Platform.valid = false; config("heaters", "true", "ventilation", "true"); start(); h.advance(9000);
  Platform.valid = true; h.advance(3000);
  check(commands().equals("driver=5") && status("heaters").startsWith("Skipped this drive: the outdoor temperature is above"), "13: both waited, then ventilation ran");
  // 15. A remote start (#79): the head unit boots with the car on and the wheel's first requests are dropped. It's resent until it reads on.
  boot(5.0); Platform.wheelDrops = 2; config("heaters", "true"); start();
  check(commands().equals("driver=8 wheel=1") && status("heaters").equals("Driver seat (3 High): request accepted. Steering wheel: turning on."), "15: first request");
  check(!Platform.started.containsKey("heaters.wheel"), "15: the wheel's card waits for the car to report it on");
  pass(6000); check(commands().equals("driver=8 wheel=1 wheel=1"), "15: resent six seconds later");
  pass(8000);
  check(commands().equals("driver=8 wheel=1 wheel=1 wheel=1") && status("heaters").equals("Driver seat (3 High): request accepted. Steering wheel: on, after 3 requests."), "15: on after the third");
  check("50 100".equals(Platform.started.get("heaters.wheel")), "15: started record " + Platform.started);
  pass(60000); check(Platform.commands.size() == 4, "15: never resent once on, so turning it off by hand sticks");
  // Never turns on: resent every six seconds for two minutes, then it says so.
  boot(5.0); Platform.wheelDrops = 1000; config("heaters", "true"); start(); pass(120000);
  check(Platform.commands.size() == 21 && status("heaters").equals("Driver seat (3 High): request accepted. Steering wheel: didn't turn on. The car still reported it off two minutes after the first of 20 requests."), "15: gave up");
  pass(30000); check(Platform.commands.size() == 21, "15: and stops");
  // Unreadable: one request, as before, never resent over a heater turned off by hand.
  boot(5.0); Platform.wheelDrops = 1; Platform.wheelUnread = true; config("heaters", "true"); start(); pass(120000);
  check(commands().equals("driver=8 wheel=1") && status("heaters").endsWith("Steering wheel: request sent, but the car didn't report whether the wheel turned on."), "15: unreadable");
  // The car is turned off before the wheel comes on.
  boot(5.0); Platform.wheelDrops = 1000; config("heaters", "true"); start(); pass(4000); Platform.ignition = false; pass(4000);
  int sent = Platform.commands.size(); pass(30000);
  check(Platform.commands.size() == sent && status("heaters").endsWith("Steering wheel: the car was turned off before it reported the wheel on."), "15: car turned off");
  System.out.println("14 heater and ventilation runtime scenarios passed (mapped fixtures; no real vehicle writes)");
 }
}
""")

production = ROOT / "tweaks-core/src/main/java/com/tilepad/tweakcore"
names = ["Config", "Files", "Firmware", "HeaterPolicy", "SeatClimate", "TweaksRuntime", "VehicleLocation", "VentilationPolicy", "LivePatchTweaks", "CommandFailure", "WirelessFeatures", "SelfUpdate", "ZipProbe"]
classes = work / "classes"
classes.mkdir()
subprocess.run(
    ["javac", "--release", "8", "-d", str(classes), *map(str, (work / "src").rglob("*.java")), *[str(production / f"{n}.java") for n in names]],
    check=True,
)
r = subprocess.run(
    ["java", f"-Dfixture.state={work / 'state'}", "-cp", str(classes), "com.tilepad.tweakcore.HeaterRuntimeTest"],
    check=True,
    stdout=subprocess.PIPE,
    text=True,
    timeout=30,
)
print(r.stdout.strip())
