package dev.local.cardot.adb;

import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;

/** 只读诊断：列出车机上与远程 ADB 相关的实际状态，不做任何推测。 */
public final class AdbDiagnostics {
    private AdbDiagnostics() {}

    public static String report() {
        RemoteAdb.Device device = new RemoteAdb.Device();
        StringBuilder out = new StringBuilder();
        line(out, "应用 UID：" + android.os.Process.myUid());
        line(out, "系统版本：" + Build.VERSION.RELEASE + " / API " + Build.VERSION.SDK_INT);
        line(out, "设备：" + Build.BRAND + " " + Build.MODEL + " (" + Build.DEVICE + ")");
        line(out, "构建类型：" + prop(device, "ro.build.type"));
        line(out, "ro.secure：" + prop(device, "ro.secure"));
        line(out, "ro.debuggable：" + prop(device, "ro.debuggable"));
        line(out, "ro.adb.secure：" + prop(device, "ro.adb.secure"));
        line(out, "SELinux 上下文：" + readFile("/proc/self/attr/current"));
        line(out, "init.svc.adbd：" + prop(device, "init.svc.adbd"));
        line(out, "service.adb.tcp.port：" + prop(device, "service.adb.tcp.port"));
        line(out, "persist.adb.tcp.port：" + prop(device, "persist.adb.tcp.port"));
        line(out, "su 文件：" + suPath());
        line(out, "su -c id：" + command("su", "-c", "id"));
        line(out, "应用直写端口属性：" + directWrite(device));
        line(out, "5555 状态：" + AdbSecurity.portState(device));
        return out.toString().trim();
    }

    private static void line(StringBuilder out, String value) {
        if (out.length() > 0) out.append('\n');
        out.append(value);
    }

    private static String prop(RemoteAdb.Device device, String name) {
        try {
            String value = device.read(name);
            return value.isEmpty() ? "(空)" : value;
        } catch (IOException e) {
            return "读取失败：" + e.getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "中断";
        }
    }

    private static String directWrite(RemoteAdb.Device device) {
        try {
            String current = device.read("service.adb.tcp.port");
            device.write("service.adb.tcp.port", current);
            return "允许（已写回原值 " + (current.isEmpty() ? "空" : current) + "）";
        } catch (IOException e) {
            return "拒绝：" + e.getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "中断";
        }
    }

    private static String readFile(String path) {
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(new FileInputStream(path), "UTF-8"))) {
            String value = in.readLine();
            return value == null || value.isEmpty() ? "(空)" : value.trim();
        } catch (IOException e) {
            return "不可读：" + e.getMessage();
        }
    }

    private static String suPath() {
        String[] candidates = {"/system/xbin/su", "/system/bin/su", "/sbin/su",
                "/vendor/bin/su", "/su", "/data/adb/magisk", "/data/magisk"};
        StringBuilder found = new StringBuilder();
        for (String path : candidates) {
            if (!new File(path).exists()) continue;
            if (found.length() > 0) found.append("、");
            found.append(path);
        }
        return found.length() == 0 ? "未发现" : found.toString();
    }

    private static String command(String... args) {
        Process process = null;
        try {
            process = new ProcessBuilder(args).redirectErrorStream(true).start();
            final Process running = process;
            final StringBuilder output = new StringBuilder();
            Thread reader = new Thread(() -> {
                try (BufferedReader in = new BufferedReader(
                        new InputStreamReader(running.getInputStream(), "UTF-8"))) {
                    String value;
                    while ((value = in.readLine()) != null) output.append(value).append(' ');
                } catch (IOException ignored) {
                }
            }, "cardot-diag-reader");
            reader.start();

            Integer code = null;
            long deadline = System.currentTimeMillis() + 3000;
            while (System.currentTimeMillis() < deadline) {
                try {
                    code = process.exitValue();
                    break;
                } catch (IllegalThreadStateException waiting) {
                    Thread.sleep(50);
                }
            }
            if (code == null) {
                process.destroy();
                return "超时（3 秒，可能在等待授权）";
            }
            reader.join(200);
            String text = output.toString().trim();
            if (code == 0) return text.isEmpty() ? "成功" : text;
            return "失败(" + code + ")" + (text.isEmpty() ? "" : "：" + text);
        } catch (IOException e) {
            return "不可用：" + e.getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "中断";
        } finally {
            if (process != null) process.destroy();
        }
    }
}
