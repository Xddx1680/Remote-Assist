import re, subprocess, sys, time

PKG = "com.xddx.remoteassist"

def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, text=True, errors="replace").stdout

def fail(why):
    print("FAIL", why)
    print(adb("logcat", "-d", "-t", "200", "AndroidRuntime:E", "RemoteAssist:W", "E2E:I", "*:S"))
    sys.exit(1)

def wait(name):
    for _ in range(60):
        found = re.findall(rf"^{name} (\S+) (\S+)", adb("logcat", "-d", "-v", "raw", "-s", "E2E"), re.M)
        if found:
            return found[-1]
        time.sleep(1)
    fail("ไม่พบ " + name)

def tap(point):
    adb("shell", "input", "tap", *point)

print(adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk"))
adb("shell", "settings", "put", "secure", "enabled_accessibility_services", f"{PKG}/{PKG}.ControlService")
adb("shell", "settings", "put", "secure", "accessibility_enabled", "1")
adb("shell", "appops", "set", PKG, "PROJECT_MEDIA", "allow")
time.sleep(5)
adb("logcat", "-c")
adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")
tap(wait("share"))
code = wait("code")[0]
x, y = wait("stop")
width, height = map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1])
helper = subprocess.Popen(["java", "-cp", "e2e/out", "com.xddx.remoteassist.E2E", code, str(int(x) / width), str(int(y) / height)])
tap(wait("allow"))
if helper.wait(120) != 0:
    fail("ผู้ช่วยจำลองไม่ผ่าน")
wait("stopped")
print("PASS")
